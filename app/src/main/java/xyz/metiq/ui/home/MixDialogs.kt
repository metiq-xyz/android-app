package xyz.metiq.ui.home

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import xyz.metiq.CustomSounds
import xyz.metiq.MAX_CUSTOM_MIX_NAME_LENGTH
import xyz.metiq.R
import xyz.metiq.ui.theme.Inter

@Composable
internal fun SaveMixDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.mix_save_title), fontFamily = Inter) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(MAX_CUSTOM_MIX_NAME_LENGTH) },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.mix_save_name_hint), fontFamily = Inter) },
            )
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onSave(name.trim().replace('|', ' ')) },
            ) { Text(stringResource(R.string.mix_save_confirm), fontFamily = Inter) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.dialog_cancel), fontFamily = Inter)
            }
        },
    )
}

@Composable
internal fun DeleteMixDialog(
    mixName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.mix_delete_title), fontFamily = Inter) },
        text = { Text(stringResource(R.string.mix_delete_message, mixName), fontFamily = Inter) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.mix_delete_confirm), fontFamily = Inter)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.dialog_cancel), fontFamily = Inter)
            }
        },
    )
}

@Composable
internal fun UpdateMixDialog(
    mixName: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.mix_update_title), fontFamily = Inter) },
        text = { Text(stringResource(R.string.mix_update_message, mixName), fontFamily = Inter) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.mix_update), fontFamily = Inter)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.dialog_cancel), fontFamily = Inter)
            }
        },
    )
}

/**
 * Asks for a sound's name. For a [new] sound the field starts empty, and leaving it that way keeps
 * the file's name, shown as the hint.
 */
@Composable
internal fun SoundNameDialog(
    currentName: String,
    new: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var name by remember {
        val start = if (new) "" else currentName
        mutableStateOf(TextFieldValue(start, TextRange(0, start.length)))
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val canSave = new || name.text.isNotBlank()

    fun save() {
        if (canSave) onSave(name.text.trim().ifEmpty { currentName })
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(if (new) R.string.custom_name_title else R.string.custom_rename_title),
                fontFamily = Inter,
            )
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { if (it.text.length <= CustomSounds.MAX_NAME_LENGTH) name = it },
                singleLine = true,
                placeholder = { Text(currentName, fontFamily = Inter, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { save() }),
                modifier = Modifier.focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(enabled = canSave, onClick = ::save) {
                Text(stringResource(R.string.mix_save_confirm), fontFamily = Inter)
            }
        },
        // A new sound is already in: there's nothing to cancel, only a name to leave as it is.
        dismissButton = if (new) {
            null
        } else {
            {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.dialog_cancel), fontFamily = Inter)
                }
            }
        },
    )
}
