package xyz.metiq.ui.home

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import xyz.metiq.ui.theme.LocalMetiqColors

/**
 * A bottom sheet in the app's colors, always fully open. Material wraps the drag handle in its own
 * clickable, so the only way to drop the handle's ripple is to turn ripples off around the sheet
 * and back on for its content.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MetiqSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val tokens = LocalMetiqColors.current
    val ripple = LocalRippleConfiguration.current
    CompositionLocalProvider(LocalRippleConfiguration provides null) {
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = tokens.foreground,
            contentColor = tokens.textPrimary,
        ) {
            CompositionLocalProvider(LocalRippleConfiguration provides ripple) { content() }
        }
    }
}
