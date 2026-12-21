package xyz.metiq.ui.home

import android.view.WindowManager
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SwipeVertical
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import xyz.metiq.R
import xyz.metiq.ui.theme.Inter
import xyz.metiq.ui.theme.LocalMetiqColors

// Orbs are always sized to fit this many across, even in grids with shorter rows, so they're the
// same size everywhere.
private const val GRID_COLUMNS = 3
private val GRID_COLUMN_SPACING: Dp = 8.dp
private val GRID_ROW_SPACING: Dp = 10.dp

// Covers the orb plus the gap and level arc around it.
private val MAX_ORB_BOX_SIZE: Dp = 102.dp
private val ORB_BORDER_WIDTH: Dp = 1.dp
private const val MIN_ORB_CONTRAST = 1.5f

// How much wider than its orb a cell can get, which gives long labels some room.
private val MAX_CELL_EXTRA_WIDTH: Dp = 20.dp
private val ARC_WIDTH: Dp = 4.dp
private val ARC_GAP: Dp = 4.dp
private val PLAIN_RING_WIDTH: Dp = 2.dp
private val PLAIN_RING_GAP: Dp = 4.dp
private val LABEL_REST_LIFT: Dp = 6.dp
private val ORB_ICON_SIZE: Dp = 34.dp

// Finger travel for the full 0-100% range. Independent of the orb's size: the drag is relative
// and can leave the orb, which is what makes it more precise than a slider that fits in a cell.
private val DRAG_TRAVEL: Dp = 200.dp
private const val DRAG_SCALE = 1.06f
private const val ARC_ANIM_MS = 250

// Gap between the fingertip and the readout, so the finger doesn't cover it.
private val READOUT_FINGER_GAP: Dp = 40.dp
private val READOUT_ORB_GAP: Dp = 6.dp

// The window the readout moves in: wide enough for "100%" at the largest font size.
private val READOUT_WINDOW_WIDTH: Dp = 120.dp
private val READOUT_WINDOW_MIN_HEIGHT: Dp = 64.dp

// From the status bar to the hint, which puts it over the logo.
private val DRAG_HINT_TOP_GAP: Dp = 27.dp

private const val DRAG_HINT_MS = 6000L
private const val DRAG_HINT_FADE_MS = 200

// Less than this can be a sloppy tap or an attempt to scroll, so the hint comes back.
private const val MIN_LEARNED_DRAG = 0.05f

/** The noise colors as a 2x2 grid of orbs. One plays at a time: picking another swaps it. */
@Composable
internal fun NoiseOrbGrid(
    levels: Map<String, Float>,
    onToggle: (String) -> Unit,
    onLevel: (String, Float) -> Unit,
    onLevelSettled: (String) -> Unit,
    dragLearned: Boolean,
    onDragLearned: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalMetiqColors.current
    val dragHint = rememberDragHint()
    OrbGrid(
        items = NOISE_COLORS,
        perRow = 2,
        modifier = modifier,
    ) { noise, boxSize, cellModifier ->
        OrbSlider(
            label = stringResource(noise.labelRes),
            orbColor = noiseColorFor(noise.id),
            level = levels[noise.id],
            onToggle = {
                dragHint.onTap(noise.id, picks = noise.id !in levels)
                onToggle(noise.id)
            },
            onLevel = { onLevel(noise.id, it) },
            onLevelSettled = { onLevelSettled(noise.id) },
            showDragHint = !dragLearned && dragHint.orbId == noise.id,
            onDragLearned = {
                // Saving that takes a moment, and the hint would flash back until then.
                dragHint.clear()
                if (!dragLearned) onDragLearned()
            },
            boxSize = boxSize,
            modifier = cellModifier,
            orbBorder = if (noise.id == "white") tokens.subtleFill else null,
        )
    }
}

/** Every ambient sound as a grid of orbs, freely layered. */
@Composable
internal fun AmbientOrbGrid(
    levels: Map<String, Float>,
    onToggle: (String) -> Unit,
    onLevel: (String, Float) -> Unit,
    onLevelSettled: (String) -> Unit,
    dragLearned: Boolean,
    onDragLearned: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalMetiqColors.current
    val dragHint = rememberDragHint()
    OrbGrid(
        items = AMBIENT_SOUNDS,
        modifier = modifier,
    ) { sound, boxSize, cellModifier ->
        OrbSlider(
            label = stringResource(sound.labelRes),
            orbColor = lerp(ambientAccentFor(sound.id), tokens.accentHighlight, 0.40f),
            level = levels[sound.id],
            onToggle = {
                dragHint.onTap(sound.id, picks = sound.id !in levels)
                onToggle(sound.id)
            },
            onLevel = { onLevel(sound.id, it) },
            onLevelSettled = { onLevelSettled(sound.id) },
            showDragHint = !dragLearned && dragHint.orbId == sound.id,
            onDragLearned = {
                // Saving that takes a moment, and the hint would flash back until then.
                dragHint.clear()
                if (!dragLearned) onDragLearned()
            },
            boxSize = boxSize,
            modifier = cellModifier,
        ) { tint ->
            val iconModifier = Modifier.size(ORB_ICON_SIZE)
            when {
                sound.iconVector != null ->
                    Icon(sound.iconVector, contentDescription = null, tint = tint, modifier = iconModifier)

                sound.iconResId != null ->
                    Icon(painterResource(sound.iconResId), contentDescription = null, tint = tint, modifier = iconModifier)
            }
        }
    }
}

/** The binaural bands, with what each is for. Picking one replaces the band that was playing. */
@Composable
internal fun BinauralOrbGrid(
    levels: Map<String, Float>,
    onToggle: (String) -> Unit,
    onLevel: (String, Float) -> Unit,
    onLevelSettled: (String) -> Unit,
    dragLearned: Boolean,
    onDragLearned: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalMetiqColors.current
    val dragHint = rememberDragHint()
    OrbGrid(
        items = BINAURAL_BANDS,
        modifier = modifier,
    ) { band, boxSize, cellModifier ->
        OrbSlider(
            label = stringResource(band.labelRes),
            detail = stringResource(band.feelRes),
            orbColor = lerp(binauralAccentFor(band.id), tokens.accentHighlight, 0.40f),
            level = levels[band.id],
            onToggle = {
                dragHint.onTap(band.id, picks = band.id !in levels)
                onToggle(band.id)
            },
            onLevel = { onLevel(band.id, it) },
            onLevelSettled = { onLevelSettled(band.id) },
            showDragHint = !dragLearned && dragHint.orbId == band.id,
            onDragLearned = {
                // Saving that takes a moment, and the hint would flash back until then.
                dragHint.clear()
                if (!dragLearned) onDragLearned()
            },
            boxSize = boxSize,
            modifier = cellModifier,
        ) { tint ->
            BandGlyph(glyph = band.glyph, color = tint)
        }
    }
}

/**
 * The sounds of one mix, for the mix editor: each orb drags its volume. A sound dragged or tapped
 * off stays in the grid, so it can be tapped back on.
 */
@Composable
internal fun MixOrbGrid(
    ids: List<String>,
    levels: Map<String, Float>,
    onToggle: (String) -> Unit,
    onLevel: (String, Float) -> Unit,
    onLevelSettled: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalMetiqColors.current
    OrbGrid(items = ids, modifier = modifier) { id, boxSize, cellModifier ->
        val noise = NOISE_COLORS.firstOrNull { it.id == id }
        val sound = AMBIENT_SOUNDS.firstOrNull { it.id == id }
        val band = BINAURAL_BANDS.firstOrNull { it.id == id }
        OrbSlider(
            label = soundName(id),
            orbColor = when {
                noise != null -> noiseColorFor(id)
                band != null -> lerp(binauralAccentFor(id), tokens.accentHighlight, 0.40f)
                else -> lerp(ambientAccentFor(id), tokens.accentHighlight, 0.40f)
            },
            level = levels[id],
            onToggle = { onToggle(id) },
            onLevel = { onLevel(id, it) },
            onLevelSettled = { onLevelSettled(id) },
            boxSize = boxSize,
            modifier = cellModifier,
            orbBorder = if (id == "white") tokens.subtleFill else null,
            icon = if (noise == null) {
                { tint -> MixOrbIcon(sound, band, tint) }
            } else {
                null
            },
        )
    }
}

@Composable
private fun MixOrbIcon(sound: AmbientSound?, band: BinauralBand?, tint: Color) {
    val iconModifier = Modifier.size(ORB_ICON_SIZE)
    when {
        band != null -> BandGlyph(glyph = band.glyph, color = tint)
        sound?.iconVector != null -> Icon(sound.iconVector, contentDescription = null, tint = tint, modifier = iconModifier)
        sound?.iconResId != null ->
            Icon(painterResource(sound.iconResId), contentDescription = null, tint = tint, modifier = iconModifier)
    }
}

/** Picks the orb that explains the drag: the one just tapped, for a few seconds. */
private class DragHintState {
    var orbId by mutableStateOf<String?>(null)
        private set

    fun onTap(id: String, picks: Boolean) {
        orbId = id.takeIf { picks }
    }

    fun clear() {
        orbId = null
    }
}

@Composable
private fun rememberDragHint(): DragHintState {
    val state = remember { DragHintState() }
    LaunchedEffect(state.orbId) {
        if (state.orbId == null) return@LaunchedEffect
        delay(DRAG_HINT_MS)
        state.clear()
    }
    return state
}

/**
 * A band's Greek letter. Drawn rather than a [Text], whose semantics node would sit inside the orb
 * and stop it from being announced as a picked slider.
 */
@Composable
private fun BandGlyph(glyph: String, color: Color) {
    val measurer = rememberTextMeasurer()
    val layout = measurer.measure(
        text = glyph,
        style = TextStyle(fontFamily = Inter, fontSize = 30.sp, fontWeight = FontWeight.SemiBold),
    )
    Canvas(modifier = Modifier.fillMaxSize()) {
        drawText(
            textLayoutResult = layout,
            color = color,
            topLeft = Offset((size.width - layout.size.width) / 2f, (size.height - layout.size.height) / 2f),
        )
    }
}

/** Lays [items] out in centered rows. Orbs shrink to fit narrow screens and stay close on wide ones. */
@Composable
private fun <T> OrbGrid(
    items: List<T>,
    modifier: Modifier = Modifier,
    perRow: Int = GRID_COLUMNS,
    orb: @Composable (item: T, boxSize: Dp, cellModifier: Modifier) -> Unit,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val cellWidth = ((maxWidth - GRID_COLUMN_SPACING * (GRID_COLUMNS - 1)) / GRID_COLUMNS)
            .coerceAtMost(MAX_ORB_BOX_SIZE + MAX_CELL_EXTRA_WIDTH)
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(GRID_ROW_SPACING),
        ) {
            items.chunked(perRow).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(GRID_COLUMN_SPACING)) {
                    row.forEach { item ->
                        orb(item, cellWidth.coerceAtMost(MAX_ORB_BOX_SIZE), Modifier.width(cellWidth))
                    }
                }
            }
        }
    }
}

/**
 * An orb that is its own volume slider. Tapping toggles the sound. While the sound is picked, an
 * arc around the orb shows its level and a vertical drag changes it, relative to where it was.
 * Orbs that aren't picked leave drags alone, so the list behind them still scrolls.
 *
 * Without [onLevel] the orb only toggles, and a thin plain ring marks it as picked.
 *
 * [showDragHint] puts a note about the drag atop the screen; [onDragLearned] is called after any drag
 * long enough to be on purpose.
 */
@Composable
private fun OrbSlider(
    label: String,
    orbColor: Color,
    level: Float?,
    onToggle: () -> Unit,
    boxSize: Dp,
    modifier: Modifier = Modifier,
    onLevel: ((Float) -> Unit)? = null,
    onLevelSettled: () -> Unit = {},
    showDragHint: Boolean = false,
    onDragLearned: () -> Unit = {},
    detail: String? = null,
    orbBorder: Color? = null,
    icon: (@Composable (tint: Color) -> Unit)? = null,
) {
    val tokens = LocalMetiqColors.current
    // Near-white orbs on the light card would have an invisible arc: use an outline color instead.
    val arcColor = if (contrastRatio(orbColor, tokens.foreground) < MIN_ORB_CONTRAST) tokens.textSecondary else orbColor
    val active = level != null
    val draggable = active && onLevel != null
    val latestLevel by rememberUpdatedState(level)
    val latestOnLevel by rememberUpdatedState(onLevel)
    val latestOnLevelSettled by rememberUpdatedState(onLevelSettled)
    val latestOnDragLearned by rememberUpdatedState(onDragLearned)
    var dragging by remember { mutableStateOf(false) }
    // Popups aren't clipped, so the hint has to go when its orb is scrolled or swiped away.
    var onScreen by remember { mutableStateOf(false) }
    val fingerY = remember { mutableFloatStateOf(0f) }
    val orbTop = remember { mutableFloatStateOf(0f) }

    val arcAlpha by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(ARC_ANIM_MS),
        label = "orbArcAlpha",
    )
    val arcLevel by animateFloatAsState(
        targetValue = level ?: 0f,
        // Glued to the finger during a drag, animated for taps and presets.
        animationSpec = if (dragging) snap() else tween(ARC_ANIM_MS),
        label = "orbArcLevel",
    )
    val scale by animateFloatAsState(
        targetValue = if (dragging) DRAG_SCALE else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "orbDragScale",
    )
    val hintAlpha by animateFloatAsState(
        targetValue = if (showDragHint && draggable && onScreen && !dragging) 1f else 0f,
        animationSpec = tween(DRAG_HINT_FADE_MS),
        label = "orbDragHintAlpha",
    )
    val stateText = if (level != null) percentLabel(level) else stringResource(R.string.ambient_off)

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(boxSize)
                .onGloballyPositioned {
                    val visible = it.boundsInWindow()
                    onScreen = visible.width > it.size.width / 2f && visible.height > it.size.height / 2f
                    orbTop.floatValue = it.positionInWindow().y
                }
                .pointerInput(draggable) {
                    if (!draggable) return@pointerInput
                    val travel = DRAG_TRAVEL.toPx()
                    var startLevel = 0f
                    var dragLevel = 0f
                    val finish = {
                        dragging = false
                        latestOnLevelSettled()
                        if (abs(dragLevel - startLevel) >= MIN_LEARNED_DRAG) latestOnDragLearned()
                    }
                    try {
                        detectVerticalDragGestures(
                            onDragStart = { start ->
                                startLevel = latestLevel ?: 0f
                                dragLevel = startLevel
                                fingerY.floatValue = start.y
                                dragging = true
                            },
                            onDragEnd = finish,
                            onDragCancel = finish,
                        ) { change, dragAmount ->
                            change.consume()
                            fingerY.floatValue = change.position.y
                            dragLevel = (dragLevel - dragAmount / travel).coerceIn(0f, 1f)
                            latestOnLevel?.invoke(dragLevel)
                        }
                    } finally {
                        // The sound can stop mid-drag, for example when the sleep timer ends.
                        dragging = false
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .drawBehind {
                        if (arcAlpha <= 0f) return@drawBehind
                        if (onLevel == null) {
                            val ring = PLAIN_RING_WIDTH.toPx()
                            // Grows out of the orb's edge as it fades in.
                            val from = size.minDimension / 2f - (ARC_WIDTH + ARC_GAP).toPx()
                            val to = from + PLAIN_RING_GAP.toPx() + ring / 2f
                            drawCircle(
                                color = arcColor,
                                radius = from + (to - from) * arcAlpha,
                                alpha = arcAlpha,
                                style = Stroke(ring),
                            )
                            return@drawBehind
                        }
                        val stroke = ARC_WIDTH.toPx()
                        val topLeft = Offset(stroke / 2f, stroke / 2f)
                        val arcSize = Size(size.width - stroke, size.height - stroke)
                        drawArc(
                            color = tokens.subtleFill,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            alpha = arcAlpha,
                            style = Stroke(stroke),
                        )
                        if (arcLevel <= 0f) return@drawBehind
                        drawArc(
                            color = arcColor,
                            startAngle = -90f,
                            sweepAngle = 360f * arcLevel,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            alpha = arcAlpha,
                            style = Stroke(stroke, cap = StrokeCap.Round),
                        )
                    }
                    .padding(ARC_WIDTH + ARC_GAP)
                    .clip(CircleShape)
                    .background(orbColor)
                    .then(
                        if (orbBorder != null) {
                            Modifier.border(ORB_BORDER_WIDTH, orbBorder, CircleShape)
                        } else {
                            Modifier
                        },
                    )
                    .toggleable(
                        value = active,
                        role = Role.Checkbox,
                        onValueChange = { onToggle() },
                    )
                    .semantics {
                        contentDescription = listOfNotNull(label, detail).joinToString(", ")
                        if (onLevel == null) return@semantics
                        stateDescription = stateText
                        if (level != null) {
                            progressBarRangeInfo = ProgressBarRangeInfo(level, 0f..1f)
                            setProgress { target ->
                                onLevel(target.coerceIn(0f, 1f))
                                onLevelSettled()
                                true
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                icon?.invoke(lerp(orbColor, tokens.accentShade, 0.55f))
            }
            if (dragging && level != null) {
                LevelReadout(
                    text = percentLabel(level),
                    orbTop = orbTop.floatValue,
                    fingerY = { fingerY.floatValue },
                )
            }
            if (hintAlpha > 0f) {
                DragHint(alpha = { hintAlpha })
            }
        }
        Spacer(Modifier.height(6.dp))
        Column(
            // Sits closer to the orb until the arc needs the room. Only drawn higher, so the grid
            // doesn't move when an orb is picked.
            modifier = Modifier.graphicsLayer { translationY = -LABEL_REST_LIFT.toPx() * (1f - arcAlpha) },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                color = tokens.textPrimary,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = Inter, fontSize = 14.sp, lineHeight = 17.sp),
                // The orb already announces the name.
                modifier = Modifier.clearAndSetSemantics {},
            )
            if (detail != null) {
                Text(
                    text = detail,
                    color = tokens.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFamily = Inter, fontSize = 13.sp, lineHeight = 16.sp),
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
    }
}

/**
 * The level while dragging, kept above both the orb and the finger. [orbTop] is in the window,
 * [fingerY] is relative to the orb.
 *
 * Its popup spans all the room above the orb and stays put while the text moves inside it. Moving
 * the popup itself would trail the finger, because Android animates windows to their new position.
 */
@Composable
private fun LevelReadout(text: String, orbTop: Float, fingerY: () -> Float) {
    val tokens = LocalMetiqColors.current
    val density = LocalDensity.current
    val orbGap = with(density) { READOUT_ORB_GAP.roundToPx() }
    val fingerGap = with(density) { READOUT_FINGER_GAP.toPx() }
    val statusBar = WindowInsets.statusBars.getTop(density)
    val windowHeight = (orbTop - orbGap - statusBar)
        .coerceAtLeast(with(density) { READOUT_WINDOW_MIN_HEIGHT.toPx() })
    TouchThroughPopup(
        position = { anchor, _, popup ->
            IntOffset(
                x = anchor.center.x - popup.width / 2,
                y = (anchor.top - orbGap - popup.height).coerceAtLeast(0),
            )
        },
    ) {
        Box(
            modifier = Modifier.size(READOUT_WINDOW_WIDTH, with(density) { windowHeight.toDp() }),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Text(
                text = text,
                color = tokens.foreground,
                maxLines = 1,
                style = TextStyle(
                    fontFamily = Inter,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    // Tabular digits keep the readout from jittering as the level changes.
                    fontFeatureSettings = "tnum",
                ),
                modifier = Modifier
                    .graphicsLayer {
                        val highest = (size.height - windowHeight).coerceAtMost(0f)
                        translationY = (fingerY() - fingerGap + orbGap).coerceIn(highest, 0f)
                    }
                    .background(tokens.textPrimary, CircleShape)
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .clearAndSetSemantics {},
            )
        }
    }
}

/**
 * Says that the orb can be dragged, centered at the top of the screen whichever orb was tapped.
 * TalkBack announces a slider instead, so it skips this.
 */
@Composable
private fun DragHint(alpha: () -> Float) {
    val tokens = LocalMetiqColors.current
    val density = LocalDensity.current
    val top = WindowInsets.statusBars.getTop(density) + with(density) { DRAG_HINT_TOP_GAP.roundToPx() }
    TouchThroughPopup(
        position = { _, window, popup -> IntOffset(x = (window.width - popup.width) / 2, y = top) },
    ) {
        Row(
            modifier = Modifier
                .graphicsLayer { this.alpha = alpha() }
                .background(tokens.textPrimary, CircleShape)
                .padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp)
                .clearAndSetSemantics {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.SwipeVertical,
                contentDescription = null,
                tint = tokens.foreground,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = stringResource(R.string.orb_drag_hint),
                color = tokens.foreground,
                style = TextStyle(fontFamily = Inter, fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
            )
        }
    }
}

/** Shows [content] in a popup, so nothing clips it. Touches go through to what's behind. */
@Composable
private fun TouchThroughPopup(
    position: (anchor: IntRect, window: IntSize, popup: IntSize) -> IntOffset,
    content: @Composable () -> Unit,
) {
    val latestPosition by rememberUpdatedState(position)
    val positionProvider = remember {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset = latestPosition(anchorBounds, windowSize, popupContentSize)
        }
    }
    Popup(
        popupPositionProvider = positionProvider,
        properties = PopupProperties(
            flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
        ),
        content = content,
    )
}

@Composable
internal fun percentLabel(level: Float): String =
    stringResource(R.string.sound_level_percent, (level * 100).roundToInt())

private fun contrastRatio(a: Color, b: Color): Float {
    val la = a.luminance()
    val lb = b.luminance()
    return (max(la, lb) + 0.05f) / (min(la, lb) + 0.05f)
}
