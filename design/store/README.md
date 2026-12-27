# Store images

`scripts/store-images.py` builds the 8 phone screenshots and the feature graphic
of every store locale, straight into `fastlane/metadata/android`. It takes real
captures of the app in each language and puts them in Cristina's Figma layouts.

## Setup

- `adb`, `rsvg-convert` (librsvg), Python 3 with Pillow and NumPy
- The Noto Sans Arabic and Noto Sans CJK fonts (Sen is bundled in `fonts`)
- One running 1080x2400 emulator (Pixel 7) with the app installed and opened
  once

Capturing only ever talks to an emulator. It mutes it and swaps the app's
settings, current mix and list of custom sounds while it works, then puts
everything back. The custom sounds' own files are left alone.

## When the app's screens change

```sh
scripts/store-images.py
```

This builds and installs the app, captures it in every language, and renders all
images. Look them over before committing.

If a screen moved or was renamed, adjust the taps in `capture_locale`. They find
things by their name in `strings.xml`, so translations need no changes.

To do less:

```sh
scripts/store-images.py capture --no-build it-IT # skip the build, one locale
scripts/store-images.py render                   # new captions, same captures
```

## When a language is added

1. Add the app's translation (`values-xx/strings.xml`) and the fastlane folder.
2. Copy the `en-US` block in `captions.json` to the new locale and translate it.
   Each string is one line of text. Lines that are too wide are shrunk, but the
   text next to the hand (`claims`) isn't: keep it short.
   `custom.sounds` are the names of the made-up sounds in the captures.
3. Run `scripts/store-images.py all xx-XX`.

Optional settings for a locale:

- `font`: an installed font for scripts that Sen lacks
- `rtl`: `true` for right-to-left languages
- `scale`: a factor for the text size, for scripts with tall letters

The script refuses to run while a fastlane locale has no captions.

## Uploading to Google Play

Pushing a version tag does it, right after the app itself is uploaded. To update
the listing without a release, run the "Play Store listing" workflow from the
Actions tab with "Dry run" unticked.

Either way the listing is replaced in every language with what's in
`fastlane/metadata/android`, so don't edit it in Play Console: the next upload
would undo it.

## When the design changes

`templates` holds the parts exported from Figma: the backgrounds with the logo
(`hero-left`, `screen`, `cover`), and the phone and hand with a transparent
display. Replace the files, and update the positions at the top of the script's
rendering section if things moved.
