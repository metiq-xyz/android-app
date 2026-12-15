package xyz.metiq.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwipeVertical
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.Train
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import xyz.metiq.R
import xyz.metiq.ui.theme.Inter

/** How the sounds work, opened from the question mark on the Noise and Ambient tabs. */
@Composable
internal fun HelpDialog(onDismiss: () -> Unit) {
    TipsDialog(title = stringResource(R.string.help_title), onDismiss = onDismiss) {
        OrbTips()
        Tip(Icons.Outlined.BookmarkAdd, stringResource(R.string.help_mix))
        Tip(Icons.Outlined.Settings, stringResource(R.string.help_settings))
    }
}

/** What changed in this version, shown once after an update. */
@Composable
internal fun WhatsNewDialog(onDismiss: () -> Unit) {
    TipsDialog(title = stringResource(R.string.whats_new_title), onDismiss = onDismiss) {
        Tip(Icons.Outlined.Tab, stringResource(R.string.whats_new_tabs))
        OrbTips()
        Tip(Icons.Outlined.BookmarkAdd, stringResource(R.string.whats_new_mixes))
        Tip(Icons.Outlined.Train, stringResource(R.string.whats_new_train))
    }
}

@Composable
private fun TipsDialog(
    title: String,
    onDismiss: () -> Unit,
    tips: @Composable ColumnScope.() -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontFamily = Inter) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = tips,
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.dialog_ok), fontFamily = Inter)
            }
        },
    )
}

/** The two things an orb does: tap to play, drag for volume. */
@Composable
private fun OrbTips() {
    Tip(Icons.Outlined.TouchApp, stringResource(R.string.help_tap))
    Tip(Icons.Outlined.SwipeVertical, stringResource(R.string.help_volume))
}

@Composable
private fun Tip(icon: ImageVector, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
        Text(text, fontFamily = Inter)
    }
}
