package xyz.metiq.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Tune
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

/** What changed in this version, shown once after an update. */
@Composable
internal fun WhatsNewDialog(onDismiss: () -> Unit) {
    TipsDialog(title = stringResource(R.string.whats_new_title), onDismiss = onDismiss) {
        Tip(Icons.Outlined.GridView, stringResource(R.string.whats_new_home))
        Tip(Icons.Outlined.Tune, stringResource(R.string.whats_new_mix))
        Tip(Icons.Outlined.MusicNote, stringResource(R.string.whats_new_custom))
        Tip(Icons.Outlined.BookmarkBorder, stringResource(R.string.whats_new_saved))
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

@Composable
private fun Tip(icon: ImageVector, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
        Text(text, fontFamily = Inter)
    }
}
