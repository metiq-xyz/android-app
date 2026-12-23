package xyz.metiq.ui.home

import android.icu.text.ListFormatter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import xyz.metiq.R
import xyz.metiq.ui.theme.Inter
import xyz.metiq.ui.theme.LocalMetiqColors
import kotlin.random.Random

private const val MARQUEE_PAUSE_MS = 2000
private val WAVE_BAR_IDLE = floatArrayOf(0.5f, 1f, 0.5f)

/**
 * What's in the mix: its name (or "Your mix (unsaved)", or a hint when empty) over wave bars and the
 * sound names, both scrolling when too long.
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

private fun Modifier.marquee(): Modifier = basicMarquee(
    iterations = Int.MAX_VALUE,
    initialDelayMillis = MARQUEE_PAUSE_MS,
    repeatDelayMillis = MARQUEE_PAUSE_MS,
)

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
private fun WaveBars(animating: Boolean, color: Color, modifier: Modifier = Modifier) {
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
