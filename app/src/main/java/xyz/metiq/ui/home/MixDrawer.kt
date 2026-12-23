package xyz.metiq.ui.home

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Waves
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import xyz.metiq.CustomSound
import xyz.metiq.CustomSounds
import xyz.metiq.R
import xyz.metiq.ui.theme.Inter
import xyz.metiq.ui.theme.LocalMetiqColors

/** The kinds of sound a mix is made of. */
internal enum class SoundType(@param:StringRes private val labelRes: Int, val icon: ImageVector, @param:StringRes val hintRes: Int) {
    NOISE(R.string.category_noise, Icons.Outlined.GraphicEq, R.string.section_hint),
    AMBIENT(R.string.category_ambient, Icons.Outlined.Waves, R.string.section_hint),
    BINAURAL(R.string.category_binaural, Icons.Outlined.Headphones, R.string.section_hint_binaural),
    CUSTOM(R.string.category_custom, Icons.Outlined.MusicNote, R.string.section_hint_custom);

    /** In catalog order; the user's own sounds in the order they were added. */
    val ids: List<String>
        get() = when (this) {
            NOISE -> NOISE_COLORS.map { it.id }
            AMBIENT -> AMBIENT_SOUNDS.map { it.id }
            BINAURAL -> BINAURAL_BANDS.map { it.id }
            CUSTOM -> CUSTOM_IDS
        }

    @Composable
    fun label(): String = stringResource(labelRes)
}

/** The drawer's sections, in swipe order. Null is "In mix". */
private val SECTIONS: List<SoundType?> = listOf(null) + SoundType.entries

private const val SECTION_ANIM_MS = 300
private const val SOUND_ANIM_MS = 350

/** How much of the sound animation the track takes to grow; the thumb gets the rest. */
private const val TRACK_SHARE = 0.65f

/**
 * The one drawer for the whole mix, opened on [initialTab]. Null is "In mix"; the others list every
 * sound of that type, so sounds can be added, removed and leveled without leaving the drawer.
 */
@Composable
internal fun MixDrawer(
    initialTab: SoundType?,
    playback: MixPlayback,
    mixTitle: String?,
    saveEnabled: Boolean,
    onSave: () -> Unit,
    updateShown: Boolean,
    updateEnabled: Boolean,
    onUpdate: () -> Unit,
    onAddFiles: () -> Unit,
    adding: Boolean,
    onRenameSound: (CustomSound) -> Unit,
    onDeleteSound: (CustomSound) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = LocalMetiqColors.current
    val levels = playback.levels
    val pager = rememberPagerState(initialPage = SECTIONS.indexOf(initialTab)) { SECTIONS.size }
    val scope = rememberCoroutineScope()
    val inMixVisible by remember { derivedStateOf { pager.position < 0.999f } }
    // Sounds "In mix" lists: one turned off there stays, so a mistaken tap is easy to undo. It goes
    // once the section is fully out of view, never in the middle of a swipe.
    var kept by remember { mutableStateOf(levels.keys.toSet()) }
    val lastLevels = remember { mutableStateMapOf<String, Float>() }
    // What Clear all removed, for as long as the mix stays empty.
    var cleared by remember { mutableStateOf(emptyMap<String, Float>()) }

    LaunchedEffect(inMixVisible) { kept = if (inMixVisible) levels.keys.toSet() else emptySet() }
    LaunchedEffect(levels.isEmpty()) { if (levels.isNotEmpty()) cleared = emptyMap() }

    fun toggle(id: String) {
        val level = levels[id]
        if (level != null) {
            lastLevels[id] = level
            playback.drop(id)
        } else {
            playback.toggle(id)
            lastLevels[id]?.takeIf { it > 0f }?.let { playback.setLevel(id, it) }
        }
    }

    MetiqSheet(onDismiss) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.86f)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    ProtoText(mixTitle ?: stringResource(R.string.mix_now_playing), 20, FontWeight.SemiBold)
                    ProtoText(
                        if (levels.isEmpty()) {
                            stringResource(R.string.mix_panel_empty_subtitle)
                        } else {
                            pluralStringResource(R.plurals.mix_sound_count, levels.size, levels.size)
                        },
                        13,
                        color = tokens.textSecondary,
                    )
                }
                if (levels.isNotEmpty()) {
                    TextButton(onClick = {
                        cleared = levels.toMap()
                        kept = emptySet()
                        playback.clear()
                    }) { ProtoText(stringResource(R.string.mix_clear_all), 14, FontWeight.Medium) }
                } else if (cleared.isNotEmpty()) {
                    TextButton(onClick = {
                        kept = cleared.keys
                        playback.applyMix(cleared)
                    }) { ProtoText(stringResource(R.string.mix_undo), 14, FontWeight.Medium) }
                }
                PlayPauseButton(playback.playing, levels.isNotEmpty(), playback::togglePlayPause)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(tokens.background)
                    .padding(4.dp)
                    .drawBehind {
                        // The thumb follows the pager, so it slides along with taps and swipes alike.
                        val thumb = Size(size.width / SECTIONS.size, size.height)
                        val x = thumb.width * pager.position
                        drawRoundRect(
                            color = tokens.foreground,
                            topLeft = Offset(if (layoutDirection == LayoutDirection.Rtl) size.width - thumb.width - x else x, 0f),
                            size = thumb,
                            cornerRadius = CornerRadius(14.dp.toPx()),
                        )
                    },
            ) {
                SECTIONS.forEachIndexed { page, type ->
                    DrawerTab(
                        label = type?.label() ?: stringResource(R.string.section_in_mix),
                        icon = type?.icon ?: Icons.Outlined.Tune,
                        count = if (type == null) levels.size else type.ids.count { it in levels },
                        selected = pager.currentPage == page,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (type == null) kept = levels.keys.toSet()
                        scope.launch { pager.slideTo(page) }
                    }
                }
            }
            HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
                val tab = SECTIONS[page]
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 12.dp),
                ) {
                    if (tab != null) {
                        item { ProtoText(stringResource(tab.hintRes), 13, color = tokens.textSecondary, modifier = Modifier.padding(bottom = 4.dp)) }
                        items(tab.ids, key = { it }) { id ->
                            SoundRow(
                                id,
                                playback,
                                ::toggle,
                                menu = CustomSounds.sounds.firstOrNull { it.id == id }?.let { sound ->
                                    { SoundMenu(sound.name, { onRenameSound(sound) }, { onDeleteSound(sound) }) }
                                },
                            )
                        }
                        if (tab == SoundType.CUSTOM) {
                            item(key = "add") {
                                OutlinedButton(
                                    onClick = onAddFiles,
                                    enabled = !adding,
                                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(48.dp),
                                ) {
                                    Icon(Icons.Rounded.Add, null, Modifier.size(20.dp), tokens.textPrimary)
                                    Spacer(Modifier.width(8.dp))
                                    ProtoText(stringResource(if (adding) R.string.custom_adding else R.string.custom_add_files), 15, FontWeight.Medium)
                                }
                            }
                        }
                    } else {
                        val shown = kept + levels.keys
                        if (shown.isEmpty()) {
                            item {
                                ProtoText(
                                    stringResource(R.string.mix_empty_hint),
                                    15,
                                    color = tokens.textSecondary,
                                    modifier = Modifier.padding(vertical = 16.dp),
                                )
                            }
                        }
                        SoundType.entries.forEach { type ->
                            val ids = type.ids.filter { it in shown }
                            if (ids.isNotEmpty()) {
                                item(key = type) {
                                    ProtoText(
                                        type.label(),
                                        13,
                                        FontWeight.Medium,
                                        tokens.textSecondary,
                                        Modifier.padding(top = 8.dp),
                                    )
                                }
                                items(ids, key = { it }) { id -> SoundRow(id, playback, ::toggle) }
                            }
                        }
                    }
                }
            }
            MixDrawerActions(
                saveLabel = when {
                    mixTitle != null -> stringResource(R.string.mix_saved)
                    updateShown -> stringResource(R.string.mix_save_as_new)
                    else -> stringResource(R.string.mix_save_cd)
                },
                saveEnabled = saveEnabled,
                onSave = onSave,
                updateShown = updateShown,
                updateEnabled = updateEnabled,
                onUpdate = onUpdate,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
    }
}

/** Where the pager is, in pages: 1.5 is halfway between the second and the third. */
private val PagerState.position: Float get() = currentPage + currentPageOffsetFraction

/** Unlike animateScrollToPage, which skips ahead to far pages, scrolls through every page between. */
private suspend fun PagerState.slideTo(page: Int) {
    animateScrollBy((page - position) * layoutInfo.pageSize, tween(SECTION_ANIM_MS))
    scrollToPage(page)
}

@Composable
private fun DrawerTab(
    label: String,
    icon: ImageVector,
    count: Int,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val tokens = LocalMetiqColors.current
    // Also bright when it has sounds on; the open tab stands out by the thumb behind it and its bold label.
    val color by animateColorAsState(
        if (selected || count > 0) tokens.textPrimary else tokens.textSecondary,
        label = "tabColor",
    )
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            // No ripple: it would look like a second thumb while the real one slides over.
            .selectable(selected = selected, interactionSource = null, indication = null, role = Role.Tab, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(horizontal = 14.dp).size(20.dp))
            if (count > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .widthIn(min = 16.dp)
                        .clip(CircleShape)
                        .background(tokens.typeAmbient)
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) { ProtoText("%d".format(LocalConfiguration.current.locales[0], count), 11, FontWeight.SemiBold, tokens.onType) }
            }
        }
        ProtoText(label, 11, if (selected) FontWeight.SemiBold else null, color, maxLines = 1)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SoundRow(
    id: String,
    playback: MixPlayback,
    onToggle: (String) -> Unit,
    menu: (@Composable () -> Unit)? = null,
) {
    val tokens = LocalMetiqColors.current
    val level = playback.levels[id]
    val on = level != null
    val band = BINAURAL_BANDS.firstOrNull { it.id == id }
    val name = band?.let { stringResource(it.feelRes) } ?: soundName(id)
    val orb = if (id in NOISE_IDS) noiseColorFor(id) else soundAccentFor(id)
    val accent = soundAccentFor(id)
    // Drives the whole change between off (0) and on (1). Read as late as possible, to only redraw.
    val progress = animateFloatAsState(if (on) 1f else 0f, tween(SOUND_ANIM_MS), label = "soundOn")
    val sliderVisible by remember { derivedStateOf { progress.value > 0f } }
    // The slider needs a level to show while it leaves.
    var lastLevel by remember { mutableFloatStateOf(level ?: 0f) }
    if (level != null) lastLevel = level
    val nameColor by animateColorAsState(
        if (on) tokens.textPrimary else tokens.textSecondary,
        tween(SOUND_ANIM_MS),
        label = "nameColor",
    )
    Row(
        modifier = Modifier.fillMaxWidth().height(72.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(52.dp),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(44.dp)
                    .clip(CircleShape)
                    .toggleable(value = on, role = Role.Switch, onValueChange = { onToggle(id) })
                    .semantics { contentDescription = name }
                    .background(orb)
                    .border(1.dp, tokens.subtleFill, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                SoundGlyph(id, if (orb.luminance() > 0.3f) Color(0xFF17181C) else Color.White)
            }
            StatusPill({ progress.value }, Modifier.align(Alignment.BottomEnd))
        }
        Spacer(Modifier.width(14.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .then(if (on) Modifier else Modifier.clickable(onClickLabel = stringResource(R.string.sound_add)) { onToggle(id) }),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProtoText(name, 15, FontWeight.Medium, nameColor, maxLines = 1)
                if (band != null) {
                    ProtoText(stringResource(band.labelRes), 12, color = tokens.textSecondary, modifier = Modifier.padding(start = 8.dp))
                }
            }
            if (on || sliderVisible) {
                Slider(
                    value = lastLevel,
                    onValueChange = { playback.setLevel(id, it) },
                    onValueChangeFinished = { playback.settleLevel(id) },
                    modifier = Modifier
                        .growHeight { progress.value }
                        .graphicsLayer { alpha = progress.value }
                        .alignTrack()
                        .height(32.dp)
                        .semantics { contentDescription = name },
                    thumb = {
                        Box(
                            Modifier
                                .graphicsLayer {
                                    // Last in, first out: it pops up once the track has reached it.
                                    val scale = ((progress.value - TRACK_SHARE) / (1f - TRACK_SHARE)).coerceIn(0f, 1f)
                                    scaleX = scale
                                    scaleY = scale
                                }
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(accent)
                                .border(1.dp, tokens.subtleFill, CircleShape),
                        )
                    },
                    track = {
                        val grown = (progress.value / TRACK_SHARE).coerceIn(0f, 1f)
                        Box(Modifier.fillMaxWidth().height(6.dp)) {
                            Box(Modifier.fillMaxWidth(grown).height(6.dp).clip(CircleShape).background(tokens.background))
                            Box(Modifier.fillMaxWidth(it.value.coerceIn(0f, grown)).height(6.dp).clip(CircleShape).background(accent))
                        }
                    },
                )
            }
        }
        AnimatedContent(
            targetState = on,
            transitionSpec = {
                fadeIn(tween(SOUND_ANIM_MS / 2, SOUND_ANIM_MS / 2)) togetherWith fadeOut(tween(SOUND_ANIM_MS / 2))
            },
            label = "levelLabel",
            modifier = Modifier.width(58.dp),
        ) { shownOn ->
            Text(
                text = if (shownOn) percentLabel(lastLevel) else stringResource(R.string.sound_off),
                color = if (shownOn) tokens.textPrimary else tokens.textSecondary,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = Inter, fontSize = 13.sp, fontFeatureSettings = "tnum"),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        menu?.invoke()
    }
}

/** What can be done to one of the user's own sounds. */
@Composable
private fun SoundMenu(name: String, onRename: () -> Unit, onRemove: () -> Unit) {
    val tokens = LocalMetiqColors.current
    var open by remember { mutableStateOf(false) }

    @Composable
    fun Item(labelRes: Int, onClick: () -> Unit) = DropdownMenuItem(
        text = { ProtoText(stringResource(labelRes), 15) },
        onClick = {
            open = false
            onClick()
        },
    )

    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Outlined.MoreVert, stringResource(R.string.custom_options_cd, name), Modifier.size(20.dp), tokens.textSecondary)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = tokens.cellBackground) {
            Item(R.string.custom_rename, onRename)
            Item(R.string.custom_remove_confirm, onRemove)
        }
    }
}

/** The badge on a sound: a grey "+" that turns into a green check as [progress] goes from 0 to 1. */
@Composable
private fun StatusPill(progress: () -> Float, modifier: Modifier) {
    val tokens = LocalMetiqColors.current
    Canvas(modifier.size(20.dp)) {
        val p = progress()
        val ring = 2.dp.toPx()
        drawCircle(tokens.foreground)
        drawCircle(lerp(tokens.background, tokens.typeAmbient, p), radius = size.minDimension / 2 - ring)
        // Both icons are two strokes on a 24-unit grid, so each stroke moves from one to the other.
        val unit = 12.dp.toPx() / 24f
        val origin = center - Offset(12f, 12f) * unit
        val color = lerp(tokens.textPrimary, tokens.onType, p)
        fun stroke(plusStart: Offset, plusEnd: Offset, checkStart: Offset, checkEnd: Offset) = drawLine(
            color = color,
            start = origin + lerp(plusStart, checkStart, p) * unit,
            end = origin + lerp(plusEnd, checkEnd, p) * unit,
            strokeWidth = 2.4f * unit,
            cap = StrokeCap.Round,
        )
        stroke(Offset(5f, 12f), Offset(19f, 12f), Offset(4.5f, 12.5f), Offset(9.5f, 17.5f))
        stroke(Offset(12f, 19f), Offset(12f, 5f), Offset(9.5f, 17.5f), Offset(19.5f, 7f))
    }
}

@Composable
private fun SoundGlyph(id: String, tint: Color) {
    val sound = AMBIENT_SOUNDS.firstOrNull { it.id == id }
    val band = BINAURAL_BANDS.firstOrNull { it.id == id }
    val size = Modifier.size(22.dp)
    when {
        band != null -> ProtoText(band.glyph, 20, FontWeight.SemiBold, tint)
        sound?.iconVector != null -> Icon(sound.iconVector, null, size, tint)
        sound?.iconResId != null -> Icon(painterResource(sound.iconResId), null, size, tint)
        id in NOISE_IDS -> Icon(Icons.Outlined.GraphicEq, null, size, tint)
        else -> Icon(Icons.Outlined.MusicNote, null, size, tint)
    }
}

/** Takes up a [fraction] of its height, so what's around it makes room gradually. */
private fun Modifier.growHeight(fraction: () -> Float): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, (placeable.height * fraction()).roundToInt()) { placeable.place(0, 0) }
}

/** Widens a slider by its thumb, so the track itself lines up with the text above it. */
private fun Modifier.alignTrack(): Modifier = layout { measurable, constraints ->
    val inset = 10.dp.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = inset * 2))
    layout(placeable.width - inset * 2, placeable.height) { placeable.place(-inset, 0) }
}

@Composable
private fun percentLabel(level: Float): String = stringResource(R.string.sound_level_percent, (level * 100).roundToInt())

@Composable
internal fun ProtoText(
    text: String,
    size: Int,
    weight: FontWeight? = null,
    color: Color = LocalMetiqColors.current.textPrimary,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
) = Text(
    text = text,
    color = color,
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
    style = TextStyle(fontFamily = Inter, fontSize = size.sp, fontWeight = weight),
    modifier = modifier,
)
