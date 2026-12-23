package xyz.metiq.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import xyz.metiq.R
import xyz.metiq.ui.theme.Inter
import xyz.metiq.ui.theme.LocalMetiqColors

private const val ACTION_ANIM_MS = 250
private const val LABEL_OUT_MS = 90

/**
 * The drawer's Save and Update buttons. Update is there for as long as the mix comes from a saved
 * one ([updateShown]), enabled or not, so the buttons don't move while a level is being dragged.
 */
@Composable
internal fun MixDrawerActions(
    saveLabel: String,
    saveEnabled: Boolean,
    onSave: () -> Unit,
    updateShown: Boolean,
    updateEnabled: Boolean,
    onUpdate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shownState = animateFloatAsState(if (updateShown) 1f else 0f, tween(ACTION_ANIM_MS), label = "updateShown")
    Layout(
        modifier = modifier,
        content = {
            SaveButton(saveLabel, saveEnabled, onSave)
            if (updateShown || shownState.value > 0f) {
                UpdateButton(
                    enabled = updateEnabled && updateShown,
                    onClick = onUpdate,
                    modifier = Modifier.graphicsLayer { alpha = shownState.value },
                )
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = 48.dp.roundToPx()
        val gap = 8.dp.roundToPx()
        // Update always has its final width and slides in; only Save changes size.
        val updateWidth = (width - gap) / 2
        val taken = ((updateWidth + gap) * shownState.value).roundToInt()
        val save = measurables[0].measure(Constraints.fixed(width - taken, height))
        val update = measurables.getOrNull(1)?.measure(Constraints.fixed(updateWidth, height))
        layout(width, height) {
            update?.placeRelative(taken - updateWidth - gap, 0)
            save.placeRelative(taken, 0)
        }
    }
}

@Composable
private fun SaveButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    val tokens = LocalMetiqColors.current
    val container = animatedColor(if (enabled) tokens.textPrimary else tokens.background)
    val content = animatedColor(if (enabled) tokens.background else tokens.textSecondary)
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(container, content, container, content),
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) {
        AnimatedContent(
            targetState = label,
            transitionSpec = {
                // One after the other: overlapping labels are unreadable.
                fadeIn(tween(ACTION_ANIM_MS - LABEL_OUT_MS, LABEL_OUT_MS)) togetherWith
                        fadeOut(tween(LABEL_OUT_MS)) using SizeTransform(clip = false)
            },
            contentAlignment = Alignment.Center,
            label = "saveLabel",
        ) {
            Text(
                text = it,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
            )
        }
    }
}

@Composable
private fun UpdateButton(enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val tokens = LocalMetiqColors.current
    val content = animatedColor(if (enabled) tokens.textPrimary else tokens.textSecondary)
    val border = animatedColor(if (enabled) MaterialTheme.colorScheme.outline else tokens.subtleFill)
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        border = BorderStroke(1.dp, border),
        modifier = modifier,
    ) {
        ProtoText(stringResource(R.string.mix_update), 15, color = content, maxLines = 1)
    }
}

@Composable
private fun animatedColor(target: Color): Color {
    val color by animateColorAsState(target, tween(ACTION_ANIM_MS), label = "actionColor")
    return color
}
