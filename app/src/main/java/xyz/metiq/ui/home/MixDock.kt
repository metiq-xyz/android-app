package xyz.metiq.ui.home

import android.icu.text.ListFormatter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.QueueMusic
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import xyz.metiq.R
import xyz.metiq.ui.theme.Inter
import xyz.metiq.ui.theme.LocalMetiqColors
import kotlin.random.Random

/** Shared with the tab bar, so the dock and the bar read as two equal rows of one block. */
internal val DOCK_HEIGHT: Dp = 72.dp
private val DOCK_INSET: Dp = 16.dp

/**
 * The fade from the background to transparent right above the dock. Every screen leaves at least
 * this much room at its bottom, so the fade only shows over content scrolling under it.
 */
internal val DOCK_FADE_HEIGHT: Dp = 16.dp
private const val MARQUEE_PAUSE_MS = 2000
private const val DOCK_ANIM_MS = 250
private val DOCK_CORNER: Dp = 16.dp
private val DOCK_BUTTON_SIZE: Dp = 40.dp
private val WAVE_BAR_IDLE = floatArrayOf(0.5f, 1f, 0.5f)

/**
 * The mini-player on top of the tab bar: one block with it, but on its own surface. Always the
 * same row: what's in the mix (or a hint when empty), then the timer, save, mixes and play/pause.
 */
@Composable
internal fun MixDock(
    levels: Map<String, Float>,
    playing: Boolean,
    mixTitle: String?,
    unsaved: Boolean,
    saveEnabled: Boolean,
    timerRemainingSeconds: Long?,
    onTimer: () -> Unit,
    onSave: () -> Unit,
    onMixes: () -> Unit,
    onPlayPause: () -> Unit,
    onOpen: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalMetiqColors.current
    val hasSounds = levels.isNotEmpty()
    val openLabel = stringResource(R.string.mix_panel_open_cd)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(DOCK_HEIGHT)
            .clip(RoundedCornerShape(topStart = DOCK_CORNER, topEnd = DOCK_CORNER))
            .background(tokens.foreground),
    ) {
        TimerProgress(remainingSeconds = timerRemainingSeconds, modifier = Modifier.align(Alignment.TopCenter))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(
                        if (onOpen != null) {
                            Modifier.clickable(onClickLabel = openLabel, role = Role.Button, onClick = onOpen)
                        } else {
                            Modifier
                        }
                    )
                    .padding(start = DOCK_INSET, end = 4.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                NowPlayingText(levels = levels, playing = playing, mixTitle = mixTitle)
            }
            // Tight row: 40dp targets (the icons' own size) instead of Material's 48dp minimum.
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides DOCK_BUTTON_SIZE) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DockTimerButton(remainingSeconds = timerRemainingSeconds, enabled = hasSounds, onClick = onTimer)
                    SaveButton(enabled = saveEnabled, unsaved = unsaved, onClick = onSave)
                    IconButton(onClick = onMixes) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.QueueMusic,
                            contentDescription = stringResource(R.string.mixes_title),
                            tint = tokens.textPrimary,
                        )
                    }
                    PlayPauseButton(playing = playing, enabled = hasSounds, onClick = onPlayPause)
                }
            }
        }
    }
}

/**
 * What's in the mix: its name (or "Your mix (unsaved)", or a hint when empty) over wave bars and the
 * sound names, both scrolling when too long. Shared by the dock and the expanded dock's header.
 */
@Composable
internal fun NowPlayingText(levels: Map<String, Float>, playing: Boolean, mixTitle: String?) {
    val tokens = LocalMetiqColors.current
    val hasSounds = levels.isNotEmpty()
    val locale = LocalConfiguration.current.locales[0]
    val names = soundNames(levels)
    val namesText = remember(names, locale) { ListFormatter.getInstance(locale).format(names) }
    val title = when {
        !hasSounds -> stringResource(R.string.mix_panel_empty_title)
        mixTitle != null -> mixTitle
        else -> stringResource(R.string.mix_unsaved_title)
    }
    Column {
        Text(
            text = title,
            color = tokens.textPrimary,
            maxLines = 1,
            style = TextStyle(fontFamily = Inter, fontSize = 16.sp, fontWeight = FontWeight.Medium),
            modifier = Modifier.marquee(),
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            WaveBars(
                animating = hasSounds && playing,
                color = tokens.logo,
                modifier = Modifier.size(width = 12.dp, height = 14.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (hasSounds) namesText else stringResource(R.string.mix_panel_empty_subtitle),
                color = tokens.textSecondary,
                maxLines = 1,
                style = TextStyle(fontFamily = Inter, fontSize = 13.sp),
                modifier = Modifier
                    .weight(1f, fill = false)
                    .marquee(),
            )
        }
    }
}

internal fun Modifier.marquee(): Modifier = basicMarquee(
    iterations = Int.MAX_VALUE,
    initialDelayMillis = MARQUEE_PAUSE_MS,
    repeatDelayMillis = MARQUEE_PAUSE_MS,
)

/** A hairline on the top edge that empties as the sleep timer runs out. */
@Composable
private fun TimerProgress(remainingSeconds: Long?, modifier: Modifier = Modifier) {
    val tokens = LocalMetiqColors.current
    // The timer doesn't keep its starting length: the largest value seen since it started stands in.
    var total by remember { mutableLongStateOf(0L) }
    if (remainingSeconds == null) {
        total = 0L
    } else if (remainingSeconds > total) {
        total = remainingSeconds
    }
    val fraction = if (remainingSeconds == null || total <= 0L) 0f else remainingSeconds.toFloat() / total
    val shown by animateFloatAsState(fraction, tween(DOCK_ANIM_MS), label = "timerProgress")
    if (remainingSeconds == null) return
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(2.dp)
            .drawBehind {
                val w = size.width * shown
                val rtl = layoutDirection == LayoutDirection.Rtl
                drawRect(
                    color = tokens.textPrimary.copy(alpha = 0.6f),
                    topLeft = Offset(if (rtl) size.width - w else 0f, 0f),
                    size = Size(w, size.height),
                )
            },
    )
}

@Composable
private fun DockTimerButton(remainingSeconds: Long?, enabled: Boolean, onClick: () -> Unit) {
    val tokens = LocalMetiqColors.current
    val label = stringResource(R.string.timer_label)
    val countdown = remainingSeconds?.let(::formatTimerClock)
    Row(
        modifier = Modifier
            .heightIn(min = DOCK_BUTTON_SIZE)
            .clip(CircleShape)
            .graphicsLayer { alpha = if (enabled) 1f else tokens.disabledAlpha }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { contentDescription = listOfNotNull(label, countdown).joinToString(", ") }
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Outlined.Timer,
            contentDescription = null,
            tint = tokens.textPrimary,
            modifier = Modifier.size(22.dp),
        )
        if (countdown != null) {
            Text(
                text = countdown,
                color = tokens.textPrimary,
                style = TextStyle(
                    fontFamily = Inter,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    // Tabular digits keep the dock from jittering as the seconds tick.
                    fontFeatureSettings = "tnum",
                ),
            )
        }
    }
}

/** Enabled only while the mix matches nothing saved; a dot marks it unsaved, like an unsaved file. */
@Composable
private fun SaveButton(enabled: Boolean, unsaved: Boolean, onClick: () -> Unit) {
    val tokens = LocalMetiqColors.current
    IconButton(
        onClick = onClick,
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = tokens.textPrimary,
            disabledContentColor = tokens.textPrimary.copy(alpha = tokens.disabledAlpha),
        ),
    ) {
        Box {
            Icon(imageVector = Icons.Outlined.BookmarkAdd, contentDescription = stringResource(R.string.mix_save_cd))
            if (unsaved) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 2.dp, y = (-1).dp)
                        .size(7.dp)
                        .background(tokens.logo, CircleShape),
                )
            }
        }
    }
}

@Composable
internal fun PlayPauseButton(playing: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val tokens = LocalMetiqColors.current
    val showPause = enabled && playing
    IconButton(
        onClick = onClick,
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = tokens.textPrimary,
            disabledContentColor = tokens.textPrimary.copy(alpha = tokens.disabledAlpha),
        ),
    ) {
        Icon(
            imageVector = if (showPause) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = stringResource(
                if (showPause) R.string.mix_panel_pause_cd else R.string.mix_panel_play_cd
            ),
            modifier = Modifier.size(30.dp),
        )
    }
}

/** Three bars that bounce while the mix plays and settle when it doesn't. */
@Composable
internal fun WaveBars(animating: Boolean, color: Color, modifier: Modifier = Modifier) {
    val bars = remember { WAVE_BAR_IDLE.map { Animatable(it) } }

    LaunchedEffect(animating) {
        bars.forEachIndexed { index, bar ->
            launch {
                if (!animating) {
                    bar.animateTo(WAVE_BAR_IDLE[index], tween(300, easing = FastOutSlowInEasing))
                    return@launch
                }
                val random = Random(index)
                while (true) {
                    bar.animateTo(
                        targetValue = 0.25f + random.nextFloat() * 0.75f,
                        animationSpec = tween(220 + random.nextInt(260), easing = FastOutSlowInEasing),
                    )
                }
            }
        }
    }

    Canvas(modifier = modifier) {
        val barWidth = size.width / (bars.size * 2 - 1)
        bars.forEachIndexed { index, bar ->
            val height = size.height * bar.value
            drawLine(
                color = color,
                start = Offset(barWidth * (index * 2 + 0.5f), (size.height - height) / 2f + barWidth / 2f),
                end = Offset(barWidth * (index * 2 + 0.5f), (size.height + height) / 2f - barWidth / 2f),
                strokeWidth = barWidth,
                cap = StrokeCap.Round,
            )
        }
    }
}
