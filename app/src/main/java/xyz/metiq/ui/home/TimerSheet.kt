package xyz.metiq.ui.home

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import xyz.metiq.R

@Composable
internal fun TimerSheet(
    state: SleepTimerState,
    presetsSeconds: List<Long>,
    onDismiss: () -> Unit,
) {
    SoundSheet(
        title = stringResource(R.string.timer_label),
        subtitle = null,
        onDismiss = onDismiss,
        footer = {
            TimerStartStopButton(
                state = state,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            )
        },
    ) {
        SleepTimer(state = state, presetsSeconds = presetsSeconds)
    }
}
