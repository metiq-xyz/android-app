package xyz.metiq.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Waves
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import xyz.metiq.CustomSound
import xyz.metiq.CustomSounds
import xyz.metiq.R
import xyz.metiq.ui.theme.Inter
import xyz.metiq.ui.theme.LocalMetiqColors

/** The kinds of sound a mix is made of. */
internal enum class SoundType(private val labelRes: Int?, val icon: ImageVector, val hint: String) {
    NOISE(R.string.category_noise, Icons.Outlined.GraphicEq, "Add as many as you like"),
    AMBIENT(R.string.category_ambient, Icons.Outlined.Waves, "Add as many as you like"),
    BINAURAL(R.string.category_binaural, Icons.Outlined.Headphones, "Add as many as you like · needs headphones"),
    CUSTOM(null, Icons.Outlined.MusicNote, "Your own audio files, looped. They stay on this device.");

    /** In catalog order; the user's own sounds in the order they were added. */
    val ids: List<String>
        get() = when (this) {
            NOISE -> NOISE_COLORS.map { it.id }
            AMBIENT -> AMBIENT_SOUNDS.map { it.id }
            BINAURAL -> BINAURAL_BANDS.map { it.id }
            CUSTOM -> CUSTOM_IDS
        }

    @Composable
    fun label(): String = labelRes?.let { stringResource(it) } ?: "Custom"
}

/**
 * The one drawer for the whole mix. A null [tab] is "In mix"; the others list every sound of that
 * type, so sounds can be added, removed and leveled without leaving the drawer.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MixDrawer(
    tab: SoundType?,
    onTab: (SoundType?) -> Unit,
    playback: MixPlayback,
    mixTitle: String?,
    saveEnabled: Boolean,
    onSave: () -> Unit,
    updateName: String?,
    onUpdate: () -> Unit,
    onAddFiles: () -> Unit,
    adding: Boolean,
    onDeleteSound: (CustomSound) -> Unit,
    onDismiss: () -> Unit,
) {
    val tokens = LocalMetiqColors.current
    val levels = playback.levels
    // Sounds "In mix" lists: one turned off there stays, so a mistaken tap is easy to undo.
    var kept by remember { mutableStateOf(levels.keys.toSet()) }
    val lastLevels = remember { mutableStateMapOf<String, Float>() }
    // What Clear all removed, for as long as the mix stays empty.
    var cleared by remember { mutableStateOf(emptyMap<String, Float>()) }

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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tokens.foreground,
        contentColor = tokens.textPrimary,
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.86f)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    ProtoText(mixTitle ?: stringResource(R.string.mix_now_playing), 20, FontWeight.SemiBold)
                    ProtoText(
                        when (levels.size) {
                            0 -> stringResource(R.string.mix_panel_empty_subtitle)
                            1 -> "1 sound"
                            else -> "${levels.size} sounds"
                        },
                        13,
                        color = tokens.textSecondary,
                    )
                }
                if (levels.isNotEmpty()) {
                    TextButton(onClick = {
                        cleared = levels.toMap()
                        kept = kept + levels.keys
                        playback.clear()
                    }) { ProtoText("Clear all", 14, FontWeight.Medium) }
                } else if (cleared.isNotEmpty()) {
                    TextButton(onClick = { playback.applyMix(cleared) }) { ProtoText("Undo", 14, FontWeight.Medium) }
                }
                PlayPauseButton(playback.playing, levels.isNotEmpty(), playback::togglePlayPause)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(tokens.background)
                    .padding(4.dp),
            ) {
                DrawerTab("In mix", Icons.Outlined.Tune, levels.size, tab == null, Modifier.weight(1f)) {
                    kept = levels.keys.toSet()
                    onTab(null)
                }
                SoundType.entries.forEach { type ->
                    DrawerTab(
                        label = type.label(),
                        icon = type.icon,
                        count = type.ids.count { it in levels },
                        selected = tab == type,
                        modifier = Modifier.weight(1f),
                    ) { onTab(type) }
                }
            }
            key(tab) {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 12.dp),
                ) {
                    if (tab != null) {
                        item { ProtoText(tab.hint, 13, color = tokens.textSecondary, modifier = Modifier.padding(bottom = 4.dp)) }
                        items(tab.ids, key = { it }) { id ->
                            SoundRow(
                                id,
                                playback,
                                ::toggle,
                                onDelete = CustomSounds.sounds.firstOrNull { it.id == id }?.let { sound -> { onDeleteSound(sound) } },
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
                                    ProtoText(if (adding) "Adding…" else "Add audio files", 15, FontWeight.Medium)
                                }
                            }
                        }
                    } else {
                        val shown = kept + levels.keys
                        if (shown.isEmpty()) {
                            item {
                                ProtoText(
                                    "Your mix is empty. Pick a type above to add sounds.",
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
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (updateName != null) {
                    OutlinedButton(onClick = onUpdate, modifier = Modifier.weight(1f).height(48.dp)) {
                        ProtoText(stringResource(R.string.mix_update_named, updateName), 15, maxLines = 1)
                    }
                }
                Button(
                    onClick = onSave,
                    enabled = saveEnabled,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.textPrimary,
                        contentColor = tokens.background,
                        disabledContainerColor = tokens.background,
                        disabledContentColor = tokens.textSecondary,
                    ),
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Text(
                        text = when {
                            mixTitle != null -> "Saved"
                            updateName != null -> "Save as new"
                            else -> stringResource(R.string.mix_save_cd)
                        },
                        style = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }
    }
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
    // Also bright when it has sounds on; the open tab stands out by its background and bold label.
    val color = if (selected || count > 0) tokens.textPrimary else tokens.textSecondary
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) tokens.foreground else Color.Transparent)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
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
                        .background(ON_GREEN)
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) { ProtoText("$count", 11, FontWeight.SemiBold, Color(0xFF17181C)) }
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
    onDelete: (() -> Unit)? = null,
) {
    val tokens = LocalMetiqColors.current
    val level = playback.levels[id]
    val on = level != null
    val band = BINAURAL_BANDS.firstOrNull { it.id == id }
    val name = band?.let { stringResource(it.feelRes) } ?: soundName(id)
    val orb = if (id in NOISE_IDS) noiseColorFor(id) else soundAccentFor(id)
    val accent = soundAccentFor(id)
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
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (on) ON_GREEN else tokens.background)
                    .border(2.dp, tokens.foreground, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (on) Icons.Rounded.Check else Icons.Rounded.Add,
                    contentDescription = null,
                    tint = if (on) Color(0xFF17181C) else tokens.textPrimary,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .then(if (on) Modifier else Modifier.clickable(onClickLabel = "Add") { onToggle(id) }),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProtoText(name, 15, FontWeight.Medium, if (on) tokens.textPrimary else tokens.textSecondary, maxLines = 1)
                if (band != null) {
                    ProtoText(stringResource(band.labelRes), 12, color = tokens.textSecondary, modifier = Modifier.padding(start = 8.dp))
                }
            }
            if (level != null) {
                Slider(
                    value = level,
                    onValueChange = { playback.setLevel(id, it) },
                    onValueChangeFinished = { playback.settleLevel(id) },
                    modifier = Modifier.alignTrack().height(32.dp).semantics { contentDescription = name },
                    thumb = { Box(Modifier.size(20.dp).clip(CircleShape).background(accent).border(2.dp, tokens.textPrimary, CircleShape)) },
                    track = {
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(tokens.background)) {
                            Box(Modifier.fillMaxWidth(it.value.coerceIn(0f, 1f)).height(6.dp).background(accent))
                        }
                    },
                )
            }
        }
        Text(
            text = if (level != null) percentLabel(level) else "Off",
            color = if (on) tokens.textPrimary else tokens.textSecondary,
            textAlign = TextAlign.End,
            style = TextStyle(fontFamily = Inter, fontSize = 13.sp, fontFeatureSettings = "tnum"),
            modifier = Modifier.width(52.dp),
        )
        if (onDelete != null) {
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.Delete, "Remove $name", Modifier.size(20.dp), tokens.textSecondary)
            }
        }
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

/** Widens a slider by its thumb, so the track itself lines up with the text above it. */
private fun Modifier.alignTrack(): Modifier = layout { measurable, constraints ->
    val inset = 10.dp.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = inset * 2))
    layout(placeable.width - inset * 2, placeable.height) { placeable.place(-inset, 0) }
}

internal val ON_GREEN = Color(0xFFD9F2A5)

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
