#!/usr/bin/env python3
"""Builds the Play/F-Droid screenshots and feature graphic for every store locale.

    scripts/store-images.py                  # build the app, capture it, render everything
    scripts/store-images.py capture it-IT    # only take the app captures (for some locales)
    scripts/store-images.py render ar zh-CN  # only re-render, reusing the last captures

See design/store/README.md for setup and for how to add a language.
"""

import argparse
import io
import json
import math
import os
import re
import shutil
import struct
import subprocess
import sys
import tempfile
import time
import unicodedata
import xml.etree.ElementTree as ET
from html import escape
from pathlib import Path

import numpy as np
from PIL import Image, ImageChops, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
STORE = ROOT / "design/store"
TEMPLATES = STORE / "templates"
CAPTURES = STORE / "captures"  # gitignored
FASTLANE = ROOT / "fastlane/metadata/android"
RES = ROOT / "app/src/main/res"
APK = ROOT / "app/build/outputs/apk/play/debug/app-play-debug.apk"

ACTIVITY = "xyz.metiq.MainActivity"
SETTINGS_FILE = "files/datastore/metiq_settings.preferences_pb"
SESSION_FILE = "shared_prefs/session.xml"
CUSTOM_SOUNDS_FILE = "shared_prefs/custom_sounds.xml"
REPLACED_FILES = (SETTINGS_FILE, SESSION_FILE, CUSTOM_SOUNDS_FILE)
BACKUP = CAPTURES / "backup"
SHOTS = ("home", "mix", "noise", "ambient", "binaural", "custom", "timer")

# The mix on every screen, with a bit of everything. The user's own sounds are named in captions.json,
# and all play this file.
DEMO_SOUND = ROOT / "app/src/main/assets/audio/ambient/stream.ogg"
DEMO_SOUND_ID = "custom_store"
DEMO_MIX = {"brown": 0.6, "rain": 0.45, "fire": 0.8, "theta": 0.3, f"{DEMO_SOUND_ID}0": 0.5}


def fail(message):
    sys.exit(f"error: {message}")


def debug_package():
    """The built app's id, which can have a suffix in debug builds."""
    metadata = APK.parent / "output-metadata.json"
    if not metadata.exists():
        fail("build the app first, without --no-build")
    return json.loads(metadata.read_text())["applicationId"]


def app_language(locale):
    """The app's own tag for a store locale: it-IT -> it."""
    return locale.split("-")[0]


# --- Capturing the app -------------------------------------------------------------------------


class Device:
    def __init__(self, package):
        self.package = package
        listed = subprocess.run(["adb", "devices"], capture_output=True, text=True, check=True).stdout
        emulators = re.findall(r"^(emulator-\d+)\s+device$", listed, re.M)
        # Never a real phone: capturing replaces the app's settings and mutes the device.
        if len(emulators) != 1:
            fail(f"need exactly one running emulator, found {len(emulators)}")
        self.serial = emulators[0]
        size = self.shell("wm size").split()[-1]
        if size != "1080x2400":
            fail(f"the phone frame is a Pixel 7, so the emulator must be 1080x2400, not {size}")

    def adb(self, *args, **kwargs):
        return subprocess.run(["adb", "-s", self.serial, *args], capture_output=True, check=True, **kwargs).stdout

    def shell(self, command):
        return self.adb("shell", command).decode().strip()

    def nodes(self):
        """(text, content description, center) of everything on screen."""
        dump = self.shell("uiautomator dump /sdcard/store-images.xml >/dev/null 2>&1; cat /sdcard/store-images.xml")
        try:
            tree = ET.fromstring(dump)
        except ET.ParseError:
            return []
        found = []
        for node in tree.iter("node"):
            x0, y0, x1, y1 = map(int, re.findall(r"-?\d+", node.get("bounds")))
            found.append((node.get("text"), node.get("content-desc"), ((x0 + x1) // 2, (y0 + y1) // 2)))
        return found

    def find(self, label, timeout=20):
        """Waits for a node whose text or description is the label, or starts with "label, "."""
        wanted = western_digits(label)
        deadline = time.monotonic() + timeout
        while time.monotonic() < deadline:
            for text, description, center in self.nodes():
                for value in (western_digits(text), western_digits(description)):
                    if value == wanted or value.startswith(wanted + ", "):
                        return center
            time.sleep(0.3)
        fail(f"never saw “{label}” on the emulator")

    def tap(self, label):
        x, y = self.find(label)
        self.shell(f"input tap {x} {y}")

    def screenshot(self, path, still=None, timeout=60):
        """Saves the screen, once the area in still (if any) has stopped moving."""
        path.parent.mkdir(parents=True, exist_ok=True)
        deadline = time.monotonic() + timeout
        previous = None
        while True:
            image = Image.open(io.BytesIO(self.adb("exec-out", "screencap", "-p"))).convert("RGB")
            area = image.crop(still) if still else None
            if not still or (previous and not ImageChops.difference(area, previous).getbbox()):
                break
            if time.monotonic() > deadline:
                fail(f"the screen never settled for {path.name}")
            previous = area
            time.sleep(0.3)
        image.save(path)

    def read_file(self, path):
        """One of the app's files, or None if there isn't one."""
        if self.shell(f"run-as {self.package} ls {path} 2>/dev/null") != path:
            return None
        return self.adb("exec-out", f"run-as {self.package} cat {path}")

    def write_file(self, path, data):
        """Replaces one of the app's files, or deletes it if data is None. The app must not be running."""
        if data is None:
            self.shell(f"run-as {self.package} rm -f {path}")
            return
        with tempfile.NamedTemporaryFile() as file:
            file.write(data)
            file.flush()
            os.chmod(file.name, 0o644)
            self.adb("push", file.name, "/data/local/tmp/store-images")
        self.shell(f"run-as {self.package} mkdir -p {os.path.dirname(path)}")
        self.shell(f"run-as {self.package} cp /data/local/tmp/store-images {path}")
        self.shell("rm /data/local/tmp/store-images")


def back_up(device):
    if BACKUP.exists():  # a previous run died before restoring: keep its backup
        return
    files = {path: device.read_file(path) for path in REPLACED_FILES}
    partial = BACKUP.with_name("backup-partial")
    partial.mkdir(exist_ok=True)
    for path, data in files.items():
        if data is not None:
            (partial / os.path.basename(path)).write_bytes(data)
    partial.rename(BACKUP)


def restore(device):
    for path in REPLACED_FILES:
        saved = BACKUP / os.path.basename(path)
        device.write_file(path, saved.read_bytes() if saved.exists() else None)
    shutil.rmtree(BACKUP)


def western_digits(text):
    return "".join(str(unicodedata.digit(c)) if c.isdigit() else c for c in text or "")


def app_strings(language):
    strings = {}
    for folder in ("values", f"values-{language}"):
        path = RES / folder / "strings.xml"
        if path.exists():
            for node in ET.parse(path).getroot().iter("string"):
                value = "".join(node.itertext())
                strings[node.get("name")] = re.sub(r"\\(.)", r"\1", value)
    return strings


def encode_settings(values):
    """Encodes a Preferences DataStore file (a protobuf map of name -> typed value)."""

    def varint(n):
        out = bytearray()
        while True:
            n, low = n >> 7, n & 0x7F
            out.append(low | (0x80 if n else 0))
            if not n:
                return bytes(out)

    def chunk(field, data):
        return varint(field << 3 | 2) + varint(len(data)) + data

    out = b""
    for name, value in values.items():
        if isinstance(value, bool):
            encoded = varint(1 << 3) + varint(int(value))
        elif isinstance(value, float):
            encoded = varint(2 << 3 | 5) + struct.pack("<f", value)
        elif isinstance(value, int):
            # Timestamps are longs (field 4), everything else is an int (field 3).
            encoded = varint((4 if value > 2**31 else 3) << 3) + varint(value)
        else:
            encoded = chunk(5, value.encode())
        out += chunk(1, chunk(1, name.encode()) + chunk(2, encoded))
    return out


def encode_shared_prefs(values):
    rows = "".join(f'<string name="{escape(name)}">{escape(value)}</string>' for name, value in values.items())
    return f"<?xml version='1.0' encoding='utf-8' standalone='yes' ?><map>{rows}</map>".encode()


def start_app(device, language, custom_sounds):
    now = int(time.time() * 1000)
    device.shell(f"am force-stop {device.package}")
    device.write_file(
        SETTINGS_FILE,
        encode_settings(
            {
                "language_tag": language,
                "startup_screen": "HOME",
                "theme_preference": "DARK",
                "dynamic_colors_enabled": False,
                "particles_enabled": True,
                # No dialogs on top of the screens.
                "whats_new_seen_version": 2**31 - 1,
                "rate_launch_count": 1,
                "rate_first_launch_millis": now,
                "rate_last_prompt_millis": now,
            }
        ),
    )
    ids = [f"{DEMO_SOUND_ID}{i}" for i in range(len(custom_sounds))]
    device.write_file(CUSTOM_SOUNDS_FILE, encode_shared_prefs({"order": ",".join(ids), **dict(zip(ids, custom_sounds))}))
    # The app comes back to the mix it was closed with.
    mix = ",".join(f"{sound}:{level}" for sound, level in DEMO_MIX.items())
    device.write_file(SESSION_FILE, encode_shared_prefs({"mix": mix}))
    device.shell(f"am start -W -n {device.package}/{ACTIVITY}")


def capture_locale(device, locale, captions):
    language = app_language(locale)
    if not (RES / f"values-{language}").exists() and language != "en":
        fail(f"{locale}: the app has no values-{language}/strings.xml")
    s = app_strings(language)
    settle = 2.5  # fades and the first particles

    def shoot(name, still=None):
        time.sleep(settle)
        device.screenshot(CAPTURES / locale / f"{name}.png", still)

    start_app(device, language, captions["custom"]["sounds"])
    device.find(s["mix_cabin"])  # the mixes the app comes with, added at the first launch
    time.sleep(1)
    device.tap(s["mix_panel_play_cd"])
    device.find(s["mix_panel_pause_cd"])
    # The names of the sounds scroll by, resting at their start. The bars next to them never stop.
    _, y = device.find(s["mix_unsaved_title"])
    shoot("home", still=(320, y + 30, 760, y + 90))
    device.tap(s["category_noise"])
    device.find(s["section_in_mix"])
    shoot("noise")
    for name in ("ambient", "binaural", "custom"):
        device.tap(s[f"category_{name}"])
        shoot(name)
    device.tap(s["section_in_mix"])
    shoot("mix")
    device.shell("input keyevent BACK")
    time.sleep(1)
    device.tap(s["timer_label"])
    device.tap("45m")
    shoot("timer")


def capture(locales, captions, build):
    if build:
        subprocess.run(["./gradlew", "-q", ":app:assemblePlayDebug"], cwd=ROOT, check=True)
    device = Device(debug_package())
    if build:
        device.adb("install", "-r", str(APK))

    CAPTURES.mkdir(parents=True, exist_ok=True)
    device.shell(f"am force-stop {device.package}")
    back_up(device)
    demo_sounds = {f"no_backup/custom/{DEMO_SOUND_ID}{i}" for l in locales for i in range(len(captions[l]["custom"]["sounds"]))}
    demo_allowed = device.shell("settings get global sysui_demo_allowed")
    volume = re.search(r"volume is (\d+)", device.shell("cmd media_session volume --stream 3 --get"))[1]
    demo = "am broadcast -a com.android.systemui.demo -e command"
    try:
        device.shell("cmd media_session volume --stream 3 --set 0")
        device.shell("settings put global sysui_demo_allowed 1")
        for command in (
            "enter",
            "clock -e hhmm 1000",
            "battery -e level 100 -e plugged false",
            "network -e wifi show -e level 4 -e fully true",
            "network -e mobile hide",  # it would show "3G"
            "notifications -e visible false",
        ):
            device.shell(f"{demo} {command}")
        for path in demo_sounds:
            device.write_file(path, DEMO_SOUND.read_bytes())
        for locale in locales:
            print(f"capturing {locale}", flush=True)
            capture_locale(device, locale, captions[locale])
    finally:
        device.shell(f"{demo} exit")
        allowed = "delete global sysui_demo_allowed" if demo_allowed == "null" else f"put global sysui_demo_allowed {demo_allowed}"
        device.shell(f"settings {allowed}")
        device.shell(f"am force-stop {device.package}")
        for path in demo_sounds:
            device.write_file(path, None)
        restore(device)
        device.shell(f"cmd media_session volume --stream 3 --set {volume}")


# --- Rendering ---------------------------------------------------------------------------------
# All positions come from Cristina's Figma frames, in output pixels.

SCREENSHOT = (1080, 1920)
COVER = (1024, 500)
TEXT_MAX_WIDTH = 980
BACKGROUND = "#222121"

HERO_TEXT_LEFT, HERO_TEXT_RIGHT = 142, 620  # the hand starts further right
COVER_TEXT_LEFT, COVER_TEXT_RIGHT = 169, 383

FRAME_SCREEN = (82, 83, 1847, 4014)  # where the display sits in frame.webp
FRAME_SCREEN_RADIUS = 150  # less than the frame's, which covers the rest

HAND_ANGLE = -13.73
HAND_OFFSET = (707.5, 50.8)  # hand.webp relative to the point it rotates around
HAND_PIVOTS = ((-1483.49, 634.13), (-2592.69, 634.13))  # that point on screenshots 1 and 2
HAND_SCREEN = ((2239.3, 110.6), (2850.2, 477.8), (1950.5, 1812.9), (1333.9, 1416.0))  # in hand.webp

COVER_ANGLE = -27
COVER_PHONE_WIDTH = 183.94
COVER_PHONES = (
    ("binaural", 691.5, 188.9),
    ("noise", 557, 364.5),
    ("home", 369, 5.8),
    ("timer", 507, -172.3),
    ("mix", 817, -18.6),
)


def template(name):
    return Image.open(TEMPLATES / f"{name}.webp").convert("RGBA")


def load_capture(locale, shot):
    return Image.open(CAPTURES / locale / f"{shot}.png").convert("RGBA")


def framed(locale, shot):
    """An app capture inside the straight-on phone frame."""
    frame = template("frame")
    x0, y0, x1, y1 = FRAME_SCREEN
    phone = Image.new("RGBA", frame.size)
    screen = load_capture(locale, shot).resize((x1 - x0, y1 - y0), Image.LANCZOS)
    mask = Image.new("L", screen.size)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, *screen.size), FRAME_SCREEN_RADIUS, fill=255)
    phone.paste(screen, (x0, y0), mask)
    phone.alpha_composite(frame)
    return phone


def phone_layer(locale, phones, fade=None):
    """Phones at (shot, x, y, width), fading in from the top between two heights."""
    layer = Image.new("RGBA", SCREENSHOT)
    for shot, x, y, width in phones:
        phone = framed(locale, shot)
        phone = phone.resize((width, round(phone.height * width / phone.width)), Image.LANCZOS)
        layer.alpha_composite(phone.crop((0, max(0, -y), *phone.size)), (x, max(0, y)))
    if fade:
        # Fades to the background's color and not to transparent, or its paper would show through.
        start, end = fade
        ramp = Image.new("L", (1, SCREENSHOT[1]))
        ramp.putdata([round(255 * min(1, max(0, (end - y) / (end - start)))) for y in range(SCREENSHOT[1])])
        alpha = layer.getchannel("A")
        layer.paste(BACKGROUND, mask=ramp.resize(SCREENSHOT))
        layer.putalpha(alpha)
    return layer


def rotation(angle):
    c, s = math.cos(math.radians(angle)), math.sin(math.radians(angle))
    return np.array([[c, -s], [s, c]])


def place_rotated(image, size, angle, pivot, offset=(0, 0)):
    """Draws the image on an empty canvas, rotated around the pivot."""
    inverse = rotation(-angle)
    shift = -inverse @ np.array(pivot) - np.array(offset)
    coefficients = (*inverse[0], shift[0], *inverse[1], shift[1])
    # Premultiplied, so transparent pixels don't bleed into the edges.
    return image.convert("RGBa").transform(size, Image.AFFINE, coefficients, Image.BICUBIC).convert("RGBA")


def hand_layer(locale, pivot):
    corners = [rotation(HAND_ANGLE) @ (np.array(c) + HAND_OFFSET) + pivot for c in HAND_SCREEN]
    # Drawn at double size and reduced, to keep the app's small text crisp.
    capture = load_capture(locale, "home")
    w, h = capture.size
    equations, values = [], []
    for (x, y), (u, v) in zip([c * 2 for c in corners], ((0, 0), (w, 0), (w, h), (0, h))):
        equations += [[x, y, 1, 0, 0, 0, -u * x, -u * y], [0, 0, 0, x, y, 1, -v * x, -v * y]]
        values += [u, v]
    size = (SCREENSHOT[0] * 2, SCREENSHOT[1] * 2)
    screen = capture.transform(size, Image.PERSPECTIVE, np.linalg.solve(equations, values), Image.BICUBIC)

    layer = Image.new("RGBA", SCREENSHOT)
    # Black under the screen's edge, which the photo's bezel overlaps.
    ImageDraw.Draw(layer).polygon([tuple(c) for c in corners], fill="black", outline="black", width=3)
    layer.alpha_composite(screen.reduce(2))
    # The photo's rounded screen corners cover the capture's square ones.
    layer.alpha_composite(place_rotated(template("hand"), SCREENSHOT, HAND_ANGLE, pivot, HAND_OFFSET))
    return layer


def text_layer(canvas, captions, lines, x, baseline, line_height, size, weight, spacing, color, opacity, center):
    """Text as a transparent layer, shrunk if a line is too wide.

    It's centered on x, or starts there: that's its left edge, or the right one in right-to-left languages.
    """
    size *= captions.get("scale", 1)
    family = ", ".join(["Sen", *filter(None, [captions.get("font")])])
    rtl = captions.get("rtl", False)
    if rtl:
        spacing = 0  # it would break up the joined letters
    attributes = 'direction="rtl"' if rtl else ""
    anchor = "middle" if center else "start"

    def draw(font_size, origin):
        rows = "".join(
            f'<text x="{origin}" y="{baseline + i * line_height}" {attributes}>{escape(line)}</text>'
            for i, line in enumerate(lines)
        )
        # A wide canvas, so that overflowing text is measured and not cut off.
        svg = (
            f'<svg xmlns="http://www.w3.org/2000/svg" width="{canvas[0] * 3}" height="{canvas[1]}">'
            f'<g font-family="{family}" font-size="{font_size}" font-weight="{weight}" fill="{color}" '
            f'fill-opacity="{opacity}" letter-spacing="{spacing * font_size}" text-anchor="{anchor}">{rows}</g></svg>'
        )
        png = subprocess.run(["rsvg-convert"], input=svg.encode(), capture_output=True, check=True, env=FONT_ENV)
        image = Image.open(io.BytesIO(png.stdout)).convert("RGBA")
        return image, image.getbbox()

    origin = canvas[0] + x
    image, box = draw(size, origin)
    if center and box[2] - box[0] > TEXT_MAX_WIDTH:
        size *= TEXT_MAX_WIDTH / (box[2] - box[0])
        image, box = draw(size, origin)
    return image.crop((canvas[0], 0, canvas[0] * 2, canvas[1]))


def titled_screenshot(captions, key, phones):
    image = template("screen")
    image.alpha_composite(phones)
    title, text = captions[key]["title"], captions[key]["text"]
    # A lone line sits in the middle of the space for two.
    image.alpha_composite(
        text_layer(SCREENSHOT, captions, title, 540, 205 + 46 * (2 - len(title)), 92, 92.05, 700, -0.06, "white", 1, True)
    )
    image.alpha_composite(
        text_layer(SCREENSHOT, captions, text, 540, 383 + 25 * (2 - len(text)), 50, 50, 500, -0.04, "white", 0.7, True)
    )
    return image


def render_cover(locale, captions):
    scale = 4  # drawn large and reduced, to keep the small phones smooth
    size = (COVER[0] * scale, COVER[1] * scale)
    layer = Image.new("RGBA", size)
    for shot, x, y in COVER_PHONES:
        phone = framed(locale, shot)
        width = round(COVER_PHONE_WIDTH * scale)
        phone = phone.resize((width, round(phone.height * width / phone.width)), Image.LANCZOS)
        layer.alpha_composite(place_rotated(phone, size, COVER_ANGLE, (x * scale, y * scale)))
    image = template("cover")
    x = COVER_TEXT_RIGHT if captions.get("rtl") else COVER_TEXT_LEFT
    image.alpha_composite(layer.convert("RGBa").reduce(scale).convert("RGBA"))
    image.alpha_composite(
        text_layer(COVER, captions, captions["cover"], x, 337, 25, 22.89, 700, -0.06, "#182502", 0.76, False)
    )
    return image


def render_locale(locale, captions):
    missing = [shot for shot in SHOTS if not (CAPTURES / locale / f"{shot}.png").exists()]
    if missing:
        fail(f"{locale}: no captures for {', '.join(missing)}, run “capture {locale}” first")

    claims, license_lines = captions["claims"], captions["license"]
    x = HERO_TEXT_RIGHT if captions.get("rtl") else HERO_TEXT_LEFT
    hero = template("hero-left")
    hero.alpha_composite(hand_layer(locale, HAND_PIVOTS[0]))
    hero.alpha_composite(text_layer(SCREENSHOT, captions, claims, x, 656, 83, 82.8, 700, -0.04, "white", 1, False))
    license_top = 656 + 83 * (len(claims) - 1) + 63
    hero.alpha_composite(
        text_layer(SCREENSHOT, captions, license_lines, x, license_top, 39, 39, 500, -0.04, "white", 0.7, False)
    )
    hero_right = template("screen")
    hero_right.alpha_composite(hand_layer(locale, HAND_PIVOTS[1]))

    high_phone = lambda shot: phone_layer(locale, [(shot, 90, 533, 901)])
    low_phone = lambda shot: phone_layer(locale, [(shot, 90, -61, 901)], fade=(550, 776))
    screenshots = [
        hero,
        hero_right,
        *(titled_screenshot(captions, shot, high_phone(shot)) for shot in ("mix", "noise", "ambient", "binaural", "custom")),
        titled_screenshot(captions, "timer", low_phone("timer")),  # it's a sheet at the bottom
    ]

    images = FASTLANE / locale / "images"
    (images / "phoneScreenshots").mkdir(parents=True, exist_ok=True)
    for i, image in enumerate(screenshots, 1):
        image.convert("RGB").save(images / f"phoneScreenshots/{i}.png", optimize=True)
    render_cover(locale, captions).convert("RGB").save(images / "featureGraphic.png", optimize=True)


def font_environment(folder):
    """Makes rsvg-convert see the bundled Sen next to the system's fonts."""
    config = Path(folder) / "fonts.conf"
    config.write_text(
        '<?xml version="1.0"?><!DOCTYPE fontconfig SYSTEM "fonts.dtd"><fontconfig>'
        '<include ignore_missing="yes">/etc/fonts/fonts.conf</include>'
        f"<dir>{escape(str(STORE / 'fonts'))}</dir></fontconfig>"
    )
    return {**os.environ, "FONTCONFIG_FILE": str(config)}


def render(locales, captions):
    installed = subprocess.run(["fc-list", ":", "family"], capture_output=True, text=True, check=True, env=FONT_ENV).stdout
    for locale in locales:
        font = captions[locale].get("font", "Sen")
        if font not in installed:
            fail(f"{locale}: install the “{font}” font first")
    for locale in locales:
        print(f"rendering {locale}", flush=True)
        render_locale(locale, captions[locale])


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("step", nargs="?", choices=("all", "capture", "render"), default="all")
    parser.add_argument("locales", nargs="*", help="store locales such as it-IT (default: every one)")
    parser.add_argument("--no-build", action="store_true", help="capture the app already on the emulator")
    args = parser.parse_args()

    captions = json.loads((STORE / "captions.json").read_text())
    uncaptioned = {p.name for p in FASTLANE.iterdir() if p.is_dir()} - captions.keys()
    if uncaptioned:
        fail(f"no captions in design/store/captions.json for {', '.join(sorted(uncaptioned))}")
    unknown = set(args.locales) - captions.keys()
    if unknown:
        fail(f"unknown locale {', '.join(sorted(unknown))}")
    locales = args.locales or list(captions)

    if args.step in ("all", "capture"):
        capture(locales, captions, build=not args.no_build)
    if args.step in ("all", "render"):
        global FONT_ENV
        with tempfile.TemporaryDirectory() as folder:
            FONT_ENV = font_environment(folder)
            render(locales, captions)


if __name__ == "__main__":
    main()
