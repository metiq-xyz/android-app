package xyz.metiq.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import xyz.metiq.CustomMix
import xyz.metiq.R
import xyz.metiq.ui.theme.Inter
import xyz.metiq.ui.theme.LocalMetiqColors

/** The expanded dock's sections, in order. The dock's buttons open it scrolled to one of them. */
internal enum class DockSection { MIX, TIMER, MIXES }

private val CARD_SHAPE = RoundedCornerShape(20.dp)
private val SECTION_CARD_SHAPE = RoundedCornerShape(28.dp)

/**
 * The dock opened up: the current mix with a volume orb per sound, the sleep timer, then the
 * mixes (the ones Metiq ships with are ordinary mixes too). It opens scrolled to [section].
 *
 * [mixIds] are the sounds shown in the mix: one dragged or tapped off stays, so it can come back.
 * [updateName] names the mix the current one was changed from, if any; Update
 * writes the changes back to it. [headerModifier] goes on the header, for dragging it down.
 */
@Composable
internal fun ExpandedDock(
    section: DockSection,
    mixTitle: String?,
    playing: Boolean,
    onPlayPause: () -> Unit,
    onCollapse: () -> Unit,
    headerModifier: Modifier,
    mixIds: List<String>,
    levels: Map<String, Float>,
    onToggle: (String) -> Unit,
    onLevel: (String, Float) -> Unit,
    onLevelSettled: (String) -> Unit,
    saveEnabled: Boolean,
    onSave: () -> Unit,
    updateName: String?,
    onUpdate: () -> Unit,
    timer: SleepTimerState,
    timerPresetsSeconds: List<Long>,
    mixes: List<CustomMix>,
    activeName: String?,
    onApply: (CustomMix) -> Unit,
    onEdit: (CustomMix) -> Unit,
    onDelete: (CustomMix) -> Unit,
) {
    val tokens = LocalMetiqColors.current
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = section.ordinal)
    val scope = rememberCoroutineScope()
    val hasSounds = levels.isNotEmpty()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background),
    ) {
        // The dock's surface carries over as the screen's header, under the status bar too.
        Row(
            modifier = headerModifier
                .fillMaxWidth()
                .background(tokens.foreground)
                .statusBarsPadding()
                .height(64.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onCollapse) {
                Icon(
                    imageVector = Icons.Outlined.KeyboardArrowDown,
                    contentDescription = stringResource(R.string.dock_collapse_cd),
                    tint = tokens.textPrimary,
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
            ) {
                NowPlayingText(levels = levels, playing = playing, mixTitle = mixTitle)
            }
            PlayPauseButton(playing = playing, enabled = hasSounds, onClick = onPlayPause)
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            item(key = DockSection.MIX) {
                DockSectionTitled(stringResource(R.string.mix_now_playing)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(SECTION_CARD_SHAPE)
                            .background(tokens.foreground)
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        if (mixIds.isEmpty()) {
                            Text(
                                text = stringResource(R.string.mix_panel_empty_subtitle),
                                color = tokens.textSecondary,
                                style = TextStyle(fontFamily = Inter, fontSize = 15.sp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            MixOrbGrid(
                                ids = mixIds,
                                levels = levels,
                                onToggle = onToggle,
                                onLevel = onLevel,
                                onLevelSettled = onLevelSettled,
                            )
                        }
                        // No touch-target margin around the buttons, so the card's bottom padding
                        // matches the timer card's.
                        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            ) {
                                if (updateName != null) {
                                    Button(
                                        onClick = onUpdate,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = tokens.textPrimary,
                                            contentColor = tokens.background,
                                        ),
                                        modifier = Modifier.weight(1f, fill = false),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.mix_update_named, updateName),
                                            maxLines = 1,
                                            style = TextStyle(fontFamily = Inter, fontSize = 15.sp, fontWeight = FontWeight.Medium),
                                            modifier = Modifier.marquee(),
                                        )
                                    }
                                }
                                OutlinedButton(onClick = onSave, enabled = saveEnabled) {
                                    Text(
                                        text = stringResource(R.string.mix_save_cd),
                                        color = tokens.textPrimary.copy(alpha = if (saveEnabled) 1f else tokens.disabledAlpha),
                                        style = TextStyle(fontFamily = Inter, fontSize = 15.sp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            item(key = DockSection.TIMER) {
                DockSectionTitled(stringResource(R.string.timer_label)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(SECTION_CARD_SHAPE)
                            .background(tokens.foreground)
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        SleepTimer(state = timer, presetsSeconds = timerPresetsSeconds)
                        TimerStartStopButton(state = timer)
                    }
                }
            }
            item(key = DockSection.MIXES) {
                DockSectionTitled(stringResource(R.string.mixes_title)) {
                    val onEditHere: (CustomMix) -> Unit = { mix ->
                        onEdit(mix)
                        scope.launch { listState.animateScrollToItem(DockSection.MIX.ordinal) }
                    }
                    if (mixes.isEmpty()) {
                        Text(
                            text = stringResource(R.string.mixes_empty),
                            color = tokens.textSecondary,
                            style = TextStyle(fontFamily = Inter, fontSize = 15.sp),
                            modifier = Modifier.padding(start = 4.dp),
                        )
                    } else {
                        MixCard(mixes, activeName, playing, onApply, onEditHere, onDelete)
                    }
                }
            }
        }
        Spacer(Modifier.navigationBarsPadding())
    }
}

@Composable
private fun DockSectionTitled(title: String, content: @Composable () -> Unit) {
    val tokens = LocalMetiqColors.current
    Column {
        Text(
            text = title,
            color = tokens.textPrimary,
            style = TextStyle(fontFamily = Inter, fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
            modifier = Modifier.padding(start = 4.dp, bottom = 12.dp),
        )
        content()
    }
}

/** One card holding a row per mix. The card clips the rows' swipes. */
@Composable
private fun MixCard(
    mixes: List<CustomMix>,
    activeName: String?,
    playing: Boolean,
    onApply: (CustomMix) -> Unit,
    onEdit: (CustomMix) -> Unit,
    onDelete: (CustomMix) -> Unit,
) {
    val tokens = LocalMetiqColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CARD_SHAPE)
            .background(tokens.foreground),
    ) {
        mixes.forEachIndexed { index, mix ->
            key(mix.name) {
                if (index > 0) {
                    HorizontalDivider(color = tokens.divider)
                }
                SwipeableMixRow(mix, mix.name == activeName, playing, onApply, onEdit, onDelete)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeableMixRow(
    entry: CustomMix,
    active: Boolean,
    playing: Boolean,
    onApply: (CustomMix) -> Unit,
    onEdit: (CustomMix) -> Unit,
    onDelete: (CustomMix) -> Unit,
) {
    val tokens = LocalMetiqColors.current
    val danger = MaterialTheme.colorScheme.error
    val latestEntry by rememberUpdatedState(entry)
    val latestOnEdit by rememberUpdatedState(onEdit)
    val latestOnDelete by rememberUpdatedState(onDelete)
    // Neither swipe removes the row: released past the threshold it springs straight back while
    // the edit or the delete confirm opens. Vetoing the change is the only way to get that without
    // the row first flying off; its replacement (onDismiss) runs after the row has left.
    @Suppress("DEPRECATION")
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.EndToStart -> latestOnDelete(latestEntry)
                SwipeToDismissBoxValue.StartToEnd -> latestOnEdit(latestEntry)
                SwipeToDismissBoxValue.Settled -> Unit
            }
            value == SwipeToDismissBoxValue.Settled
        },
    )
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            val deleting = state.dismissDirection == SwipeToDismissBoxValue.EndToStart
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (deleting) danger else tokens.cellBackground)
                    .padding(horizontal = 20.dp),
                contentAlignment = if (deleting) Alignment.CenterEnd else Alignment.CenterStart,
            ) {
                if (state.dismissDirection != SwipeToDismissBoxValue.Settled) {
                    Icon(
                        imageVector = if (deleting) Icons.Outlined.Delete else Icons.Outlined.Edit,
                        contentDescription = null,
                        tint = if (deleting) MaterialTheme.colorScheme.onError else tokens.textPrimary,
                    )
                }
            }
        },
    ) {
        MixRow(entry, active, playing, onApply, onEdit, onDelete)
    }
}

@Composable
private fun MixRow(
    entry: CustomMix,
    active: Boolean,
    playing: Boolean,
    onApply: (CustomMix) -> Unit,
    onEdit: (CustomMix) -> Unit,
    onDelete: (CustomMix) -> Unit,
) {
    val tokens = LocalMetiqColors.current
    val composition = soundIds(entry.layers)
        .map { id -> "${soundName(id)} ${percentLabel(entry.layers.getValue(id))}" }
        .joinToString(" · ")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(tokens.foreground)
            .clickable { onApply(entry) }
            .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (active) {
                    WaveBars(
                        animating = playing,
                        color = tokens.logo,
                        modifier = Modifier.size(width = 12.dp, height = 14.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = entry.name,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    style = TextStyle(fontFamily = Inter, fontSize = 16.sp, fontWeight = FontWeight.Medium),
                    modifier = Modifier.marquee(),
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = composition,
                color = tokens.textSecondary,
                maxLines = 1,
                style = TextStyle(fontFamily = Inter, fontSize = 13.sp),
                modifier = Modifier.marquee(),
            )
        }
        MixMenu(onEdit = { onEdit(entry) }, onDelete = { onDelete(entry) })
    }
}

/** The ⋮ on a mix row: edit or delete, the same as swiping it right or left. */
@Composable
private fun MixMenu(onEdit: () -> Unit, onDelete: () -> Unit) {
    val tokens = LocalMetiqColors.current
    val danger = MaterialTheme.colorScheme.error
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(
                imageVector = Icons.Outlined.MoreVert,
                contentDescription = stringResource(R.string.mix_options_cd),
                tint = tokens.textPrimary,
            )
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            containerColor = tokens.cellBackground,
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.mix_edit_cd), style = TextStyle(fontFamily = Inter, fontSize = 16.sp)) },
                onClick = {
                    open = false
                    onEdit()
                },
                colors = MenuDefaults.itemColors(textColor = tokens.textPrimary),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.mix_delete_confirm), style = TextStyle(fontFamily = Inter, fontSize = 16.sp)) },
                onClick = {
                    open = false
                    onDelete()
                },
                colors = MenuDefaults.itemColors(textColor = danger),
            )
        }
    }
}
