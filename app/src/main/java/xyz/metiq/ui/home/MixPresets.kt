package xyz.metiq.ui.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import xyz.metiq.CustomMix
import xyz.metiq.R
import xyz.metiq.ui.theme.Inter
import xyz.metiq.ui.theme.LocalMetiqColors

private val CHIP_HEIGHT: Dp = 34.dp
private val CHIP_SPACING: Dp = 8.dp
private const val MIX_ANIM_MS = 300

/**
 * The button that saves the current mix, then the presets: saved mixes first, then the built-in
 * ones. Only the presets scroll, so the button is always in view.
 */
@Composable
internal fun MixPresets(
    customMixes: List<CustomMix>,
    activeMix: Map<String, Float>,
    onApply: (Map<String, Float>) -> Unit,
    onStop: () -> Unit,
    onDelete: (CustomMix) -> Unit,
    saveEnabled: Boolean,
    onSave: () -> Unit,
    horizontalPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val tokens = LocalMetiqColors.current
    // Swallows what's left of a swipe at either end, so it doesn't switch tabs.
    val consumeLeftoverHorizontal = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                Offset(available.x, 0f)

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
                Velocity(available.x, 0f)
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SaveMixButton(enabled = saveEnabled, onClick = onSave)
        Row(
            modifier = Modifier
                .weight(1f)
                .nestedScroll(consumeLeftoverHorizontal)
                .fadeStart(CHIP_SPACING)
                .horizontalScroll(rememberScrollState())
                .padding(start = CHIP_SPACING, end = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(CHIP_SPACING),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            customMixes.forEach { mix ->
                key(mix.name) {
                    val active = mixMatches(activeMix, mix.layers)
                    MixChip(
                        label = mix.name,
                        active = active,
                        onClick = { if (active) onStop() else onApply(mix.layers) },
                        onDelete = { onDelete(mix) },
                    )
                }
            }
            if (customMixes.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(20.dp)
                        .background(tokens.divider),
                )
            }
            PREMADE_MIXES.forEach { preset ->
                val active = mixMatches(activeMix, preset.layers)
                MixChip(
                    label = stringResource(preset.labelRes),
                    active = active,
                    onClick = { if (active) onStop() else onApply(preset.layers) },
                )
            }
        }
    }
}

/** Fades out the first [width] of the content, so chips don't end abruptly at the save button. */
private fun Modifier.fadeStart(width: Dp): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val rtl = layoutDirection == LayoutDirection.Rtl
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Transparent, Color.Black),
                startX = if (rtl) size.width else 0f,
                endX = if (rtl) size.width - width.toPx() else width.toPx(),
            ),
            blendMode = BlendMode.DstIn,
        )
    }

@Composable
private fun MixChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    val tokens = LocalMetiqColors.current
    val container by animateColorAsState(
        targetValue = if (active) tokens.textPrimary else tokens.cellBackground,
        animationSpec = tween(MIX_ANIM_MS),
        label = "mixChipContainer",
    )
    val content by animateColorAsState(
        targetValue = if (active) tokens.foreground else tokens.textPrimary,
        animationSpec = tween(MIX_ANIM_MS),
        label = "mixChipContent",
    )

    Row(
        modifier = Modifier
            .height(CHIP_HEIGHT)
            .clip(CircleShape)
            .background(container)
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = if (onDelete != null) 8.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            color = content,
            maxLines = 1,
            style = TextStyle(fontFamily = Inter, fontSize = 15.sp),
        )
        if (onDelete != null) {
            Icon(
                imageVector = Icons.Outlined.Delete,
                contentDescription = stringResource(R.string.mix_delete_confirm),
                tint = content.copy(alpha = tokens.accentIconAlpha),
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDelete)
                    .padding(1.dp),
            )
        }
    }
}

@Composable
private fun SaveMixButton(enabled: Boolean, onClick: () -> Unit) {
    val tokens = LocalMetiqColors.current
    val contentAlpha by animateFloatAsState(
        targetValue = if (enabled) 1f else tokens.disabledAlpha,
        animationSpec = tween(MIX_ANIM_MS),
        label = "saveMixAlpha",
    )

    Box(
        modifier = Modifier
            .size(CHIP_HEIGHT)
            .clip(CircleShape)
            .background(tokens.cellBackground)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Outlined.BookmarkAdd,
            contentDescription = stringResource(R.string.mix_save_cd),
            tint = tokens.textPrimary,
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer { alpha = contentAlpha },
        )
    }
}
