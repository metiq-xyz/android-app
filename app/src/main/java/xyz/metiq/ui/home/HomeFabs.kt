package xyz.metiq.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import xyz.metiq.R
import xyz.metiq.ui.theme.Inter
import xyz.metiq.ui.theme.LocalMetiqColors

private const val FAB_COLOR_ANIM_MS = 300
private val FAB_ICON_SIZE: Dp = 24.dp

/** Opens the binaural sheet; takes the band's color and glyph while one is playing. */
@Composable
internal fun BinauralFab(bandId: String?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tokens = LocalMetiqColors.current
    val band = BINAURAL_BANDS.firstOrNull { it.id == bandId }
    val accent = band?.let { binauralAccentFor(it.id) }
    val container by animateColorAsState(
        targetValue = accent?.let { lerp(it, tokens.accentHighlight, 0.40f) } ?: tokens.cellBackground,
        animationSpec = tween(FAB_COLOR_ANIM_MS),
        label = "binauralFabColor",
    )
    val content by animateColorAsState(
        targetValue = accent?.let { lerp(it, tokens.accentShade, 0.55f) } ?: tokens.textPrimary,
        animationSpec = tween(FAB_COLOR_ANIM_MS),
        label = "binauralFabContent",
    )
    val label = stringResource(R.string.category_binaural)
    FloatingActionButton(
        onClick = onClick,
        containerColor = container,
        contentColor = content,
        modifier = modifier,
    ) {
        if (band != null) {
            val bandLabel = stringResource(band.labelRes)
            Text(
                text = band.glyph,
                style = TextStyle(fontFamily = Inter, fontSize = 24.sp, fontWeight = FontWeight.SemiBold),
                modifier = Modifier.clearAndSetSemantics { contentDescription = "$label, $bandLabel" },
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.Hearing,
                contentDescription = label,
                modifier = Modifier.size(FAB_ICON_SIZE),
            )
        }
    }
}

/** Opens the timer sheet; shows the countdown while a timer runs. */
@Composable
internal fun TimerFab(remainingSeconds: Long?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tokens = LocalMetiqColors.current
    val label = stringResource(R.string.timer_label)
    val countdown = remainingSeconds?.let(::formatTimerClock)
    FloatingActionButton(
        onClick = onClick,
        containerColor = tokens.cellBackground,
        contentColor = tokens.textPrimary,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .clearAndSetSemantics { contentDescription = listOfNotNull(label, countdown).joinToString(", ") },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Timer,
                contentDescription = null,
                modifier = Modifier.size(FAB_ICON_SIZE),
            )
            if (countdown != null) {
                Text(
                    text = countdown,
                    style = TextStyle(
                        fontFamily = Inter,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        // Tabular digits keep the FAB from jittering as the seconds tick.
                        fontFeatureSettings = "tnum",
                    ),
                )
            }
        }
    }
}

/** One binaural band at a time, played on top of the noise color or the ambient sounds. */
@Composable
internal fun BinauralSheet(
    levels: Map<String, Float>,
    onToggle: (String) -> Unit,
    onLevel: (String, Float) -> Unit,
    onLevelSettled: (String) -> Unit,
    dragLearned: Boolean,
    onDragLearned: () -> Unit,
    onDismiss: () -> Unit,
) {
    SoundSheet(
        title = stringResource(R.string.category_binaural),
        subtitle = stringResource(R.string.sheet_binaural_single),
        onDismiss = onDismiss,
        notice = {
            SheetNotice(
                icon = Icons.Outlined.Headphones,
                text = stringResource(R.string.binaural_headphone_notice),
            )
        },
    ) {
        BinauralOrbGrid(
            levels = levels,
            onToggle = onToggle,
            onLevel = onLevel,
            onLevelSettled = onLevelSettled,
            dragLearned = dragLearned,
            onDragLearned = onDragLearned,
            // Same width as the grids on the tabs, so the orbs come out the same size.
            modifier = Modifier.padding(horizontal = TAB_CARD_MARGIN),
        )
    }
}
