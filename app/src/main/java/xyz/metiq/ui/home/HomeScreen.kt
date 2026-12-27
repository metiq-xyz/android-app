package xyz.metiq.ui.home

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import xyz.metiq.BuildConfig
import xyz.metiq.CustomMix
import xyz.metiq.CustomSound
import xyz.metiq.CustomSounds
import xyz.metiq.MAX_CUSTOM_MIXES
import xyz.metiq.R
import xyz.metiq.Settings
import xyz.metiq.StartupScreen
import xyz.metiq.ThemePreference
import xyz.metiq.ui.FEEDBACK_URL
import xyz.metiq.ui.LicensesScreen
import xyz.metiq.ui.SUPPORT_URL
import xyz.metiq.ui.SettingsContent
import xyz.metiq.ui.components.ParticleField
import xyz.metiq.ui.components.RatePromptDialog
import xyz.metiq.ui.openStoreRating
import xyz.metiq.ui.openUrl
import xyz.metiq.ui.theme.LocalMetiqColors

private const val PARTICLE_FADE_MS = 400
private const val PARTICLE_TOTAL = 90
private const val RATE_PROMPT_DELAY_MS = 1500L

/** Dragging a level changes the mix many times a second; only where it lands is saved. */
private const val SAVE_MIX_DELAY_MS = 200L
internal val TAB_CARD_MARGIN: Dp = 8.dp

@Composable
fun HomeScreen(
    settings: Settings,
    onParticlesEnabled: (Boolean) -> Unit,
    onDynamicColors: (Boolean) -> Unit,
    onWarmth: (Float) -> Unit,
    onFadeSeconds: (Float) -> Unit,
    onTimerFadeSeconds: (Float) -> Unit,
    onRequestAudioFocus: (Boolean) -> Unit,
    onThemePreference: (ThemePreference) -> Unit,
    onStartupScreen: (StartupScreen) -> Unit,
    onBinauralVolume: (Float) -> Unit,
    onBinauralBand: (String?) -> Unit,
    onTimerPresets: (List<Long>) -> Unit,
    onCustomMixes: (List<CustomMix>) -> Unit,
    onLanguageTag: (String?) -> Unit,
    ratePromptVisible: Boolean = false,
    onRatePromptDismiss: () -> Unit = {},
    whatsNewVisible: Boolean = false,
    onWhatsNewDismiss: () -> Unit = {},
) {
    val tokens = LocalMetiqColors.current
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showLicenses by remember { mutableStateOf(false) }
    var showSaveMixDialog by remember { mutableStateOf(false) }
    var pendingMixUpdate by remember { mutableStateOf<CustomMix?>(null) }
    var pendingMixDelete by remember { mutableStateOf<CustomMix?>(null) }
    var showTimer by rememberSaveable { mutableStateOf(false) }
    val startupType = when (settings.startupScreen) {
        StartupScreen.HOME -> null
        StartupScreen.NOISE -> SoundType.NOISE
        StartupScreen.AMBIENT -> SoundType.AMBIENT
        StartupScreen.BINAURAL -> SoundType.BINAURAL
        StartupScreen.CUSTOM -> SoundType.CUSTOM
    }
    // Only the values at launch count: changing the setting doesn't open the drawer.
    var showDrawer by rememberSaveable { mutableStateOf(startupType != null) }
    // The section the drawer opens on. Null is "In mix".
    var drawerTab by rememberSaveable { mutableStateOf(startupType) }
    // One dialog per launch is enough: after what's new, the rate prompt waits for the next one.
    var whatsNewDismissed by rememberSaveable { mutableStateOf(false) }
    var baseName by remember { mutableStateOf<String?>(null) }
    val playback = rememberMixPlayback(
        binauralVolume = settings.binauralVolume,
        onBinauralBand = onBinauralBand,
        onBinauralVolume = onBinauralVolume,
    )
    val binder = playback.binder
    val timer = rememberSleepTimerState(
        onStart = { seconds -> binder?.startSleepTimer(seconds) },
        onCancel = { binder?.cancelSleepTimer() },
    )

    LaunchedEffect(binder) {
        val b = binder ?: return@LaunchedEffect
        // The service owns the countdown; when it ends it stops playback, and MixPlayback
        // clears the levels from the resulting idle state.
        b.timerRemainingSeconds.collect { remaining ->
            if (remaining != null) timer.syncFromService(remaining) else if (timer.running) timer.reset()
        }
    }

    LaunchedEffect(binder) {
        val b = binder ?: return@LaunchedEffect
        snapshotFlow { playback.levels.toMap() }.collectLatest { mix ->
            delay(SAVE_MIX_DELAY_MS)
            b.saveMix(mix)
        }
    }

    LaunchedEffect(binder, settings.warmth) {
        binder?.engine?.setWarmth(settings.warmth)
    }

    LaunchedEffect(binder, settings.fadeSeconds) {
        binder?.engine?.setFadeMillis((settings.fadeSeconds * 1000f).toLong())
    }

    LaunchedEffect(binder, settings.timerFadeSeconds) {
        binder?.engine?.setTimerFadeMillis((settings.timerFadeSeconds * 1000f).toLong())
    }

    LaunchedEffect(binder, settings.requestAudioFocus) {
        binder?.setRequestAudioFocus(settings.requestAudioFocus)
    }

    val levels = playback.levels
    val mixEmpty = levels.isEmpty()
    val activeMix = settings.customMixes.firstOrNull { mixMatches(levels, it.layers) }
    val baseMix = settings.customMixes.firstOrNull { it.name == baseName }
    LaunchedEffect(activeMix?.name, mixEmpty) {
        if (activeMix != null) baseName = activeMix.name else if (mixEmpty) baseName = null
    }
    LaunchedEffect(mixEmpty) { if (mixEmpty) timer.reset() }
    val nowPlaying = mixLabel(levels, activeMix?.name)
    LaunchedEffect(binder, nowPlaying) { binder?.setActiveLabel(nowPlaying) }

    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val particlesOn = settings.particlesEnabled && playback.playing && !mixEmpty && !showSettings &&
            lifecycleState.isAtLeast(Lifecycle.State.STARTED)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    // Sounds just added, waiting for a name one after the other.
    var unnamedSounds by remember { mutableStateOf(emptyList<CustomSound>()) }
    var pendingSoundRename by remember { mutableStateOf<CustomSound?>(null) }
    var pendingSoundDelete by remember { mutableStateOf<CustomSound?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            adding = true
            val added = uris.map { CustomSounds.add(context, it) }
            adding = false
            // What was just picked starts playing, like tapping any other sound.
            added.filterNotNull().forEach { playback.toggle(it.id) }
            unnamedSounds = unnamedSounds + added.filterNotNull()
            val failed = added.count { it == null }
            if (failed > 0) {
                val message = context.resources.getQuantityString(R.plurals.custom_add_failed, failed, failed)
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    fun openDrawer(tab: SoundType?) {
        drawerTab = tab
        showDrawer = true
    }

    // The rate prompt only comes up once the bare home screen has been left alone for a moment.
    val homeIdle = !showDrawer && !showTimer && !showSettings && !showLicenses && !showSaveMixDialog &&
            pendingMixUpdate == null && pendingMixDelete == null && unnamedSounds.isEmpty() && pendingSoundRename == null && pendingSoundDelete == null
    var ratePromptReady by remember { mutableStateOf(false) }
    LaunchedEffect(homeIdle) {
        ratePromptReady = false
        if (homeIdle) {
            delay(RATE_PROMPT_DELAY_MS)
            ratePromptReady = true
        }
    }

    BackHandler(enabled = showSettings) { showSettings = false }
    BackHandler(enabled = showLicenses) { showLicenses = false }

    Box(Modifier.fillMaxSize().background(tokens.background)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(TAB_CARD_MARGIN)
                .clip(RoundedCornerShape(32.dp))
                .background(tokens.foreground),
        ) {
            MixParticles(levels = levels, visible = particlesOn, modifier = Modifier.matchParentSize())
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().padding(top = 12.dp, start = 8.dp, end = 8.dp)) {
                    Image(
                        painter = painterResource(R.drawable.logo_metiq),
                        contentDescription = stringResource(R.string.app_name),
                        colorFilter = ColorFilter.tint(tokens.logo),
                        modifier = Modifier.align(Alignment.Center).height(32.dp),
                    )
                    IconButton(onClick = { showSettings = true }, modifier = Modifier.align(Alignment.CenterEnd)) {
                        Icon(Icons.Outlined.Settings, stringResource(R.string.settings_title), tint = tokens.textPrimary)
                    }
                }
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .heightIn(min = maxHeight)
                            .padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        ProtoText(stringResource(R.string.home_title), 22, FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        ProtoText(stringResource(R.string.home_subtitle), 14, color = tokens.textSecondary)
                        Spacer(Modifier.height(24.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                            TypeCircle(SoundType.NOISE, tokens.typeNoise, levels) { openDrawer(SoundType.NOISE) }
                            TypeCircle(SoundType.AMBIENT, tokens.typeAmbient, levels) { openDrawer(SoundType.AMBIENT) }
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                            TypeCircle(SoundType.BINAURAL, tokens.typeBinaural, levels) { openDrawer(SoundType.BINAURAL) }
                            TypeCircle(SoundType.CUSTOM, tokens.typeCustom, levels) { openDrawer(SoundType.CUSTOM) }
                        }
                    }
                }
                TimerPill(
                    remainingSeconds = timer.remainingSeconds.takeIf { timer.running },
                    enabled = !mixEmpty,
                    onClick = { showTimer = true },
                    modifier = Modifier.align(Alignment.End).padding(end = 12.dp, bottom = 12.dp),
                )
                MixCardPanel(
                    playback = playback,
                    mixes = settings.customMixes,
                    activeName = activeMix?.name,
                    onOpen = { openDrawer(null) },
                    onToggle = {
                        if (it.name == activeMix?.name) {
                            playback.clear()
                        } else {
                            playback.applyMix(it.layers)
                            baseName = it.name
                        }
                    },
                    onDelete = { pendingMixDelete = it },
                )
            }
        }

        if (showDrawer) {
            MixDrawer(
                initialTab = drawerTab,
                playback = playback,
                mixTitle = activeMix?.name,
                saveEnabled = !mixEmpty && activeMix == null && settings.customMixes.size < MAX_CUSTOM_MIXES,
                onSave = { showSaveMixDialog = true },
                updateShown = baseMix != null && !mixEmpty,
                updateEnabled = activeMix == null,
                onUpdate = { pendingMixUpdate = baseMix },
                onAddFiles = { picker.launch(arrayOf("audio/*")) },
                adding = adding,
                onRenameSound = { pendingSoundRename = it },
                onDeleteSound = { pendingSoundDelete = it },
                onDismiss = { showDrawer = false },
            )
        }
        unnamedSounds.firstOrNull()?.let { sound ->
            key(sound.id) {
                SoundNameDialog(
                    currentName = sound.name,
                    new = true,
                    onDismiss = { unnamedSounds = unnamedSounds - sound },
                    onSave = {
                        CustomSounds.rename(context, sound.id, it)
                        unnamedSounds = unnamedSounds - sound
                    },
                )
            }
        }
        pendingSoundRename?.let { sound ->
            SoundNameDialog(
                currentName = sound.name,
                new = false,
                onDismiss = { pendingSoundRename = null },
                onSave = {
                    CustomSounds.rename(context, sound.id, it)
                    pendingSoundRename = null
                },
            )
        }
        pendingSoundDelete?.let { sound ->
            AlertDialog(
                onDismissRequest = { pendingSoundDelete = null },
                title = { ProtoText(stringResource(R.string.custom_remove_title, sound.name), 20) },
                text = { ProtoText(stringResource(R.string.custom_remove_message), 14) },
                confirmButton = {
                    TextButton(onClick = {
                        playback.drop(sound.id)
                        CustomSounds.remove(context, sound.id)
                        if (settings.customMixes.any { sound.id in it.layers }) {
                            onCustomMixes(
                                settings.customMixes.map { it.copy(layers = it.layers - sound.id) }.filter { it.layers.isNotEmpty() },
                            )
                        }
                        pendingSoundDelete = null
                    }) { ProtoText(stringResource(R.string.custom_remove_confirm), 14) }
                },
                dismissButton = {
                    TextButton(onClick = { pendingSoundDelete = null }) { ProtoText(stringResource(R.string.dialog_cancel), 14) }
                },
            )
        }
        if (showTimer) {
            TimerDrawer(timer, settings.timerPresetsSeconds) { showTimer = false }
        }
        if (showSaveMixDialog) {
            SaveMixDialog(
                onDismiss = { showSaveMixDialog = false },
                onSave = { name ->
                    val snapshot = normalizeMix(levels)
                    if (snapshot.isNotEmpty()) {
                        val others = settings.customMixes.filterNot { it.name.equals(name, ignoreCase = true) }
                        // Newest first.
                        onCustomMixes((listOf(CustomMix(name, snapshot)) + others).take(MAX_CUSTOM_MIXES))
                    }
                    showSaveMixDialog = false
                },
            )
        }
        pendingMixUpdate?.let { mix ->
            UpdateMixDialog(
                mixName = mix.name,
                onDismiss = { pendingMixUpdate = null },
                onConfirm = {
                    // The sleep timer can empty the mix while the dialog is open.
                    val snapshot = normalizeMix(levels)
                    if (snapshot.isNotEmpty()) {
                        // Updating is saving too, so the mix moves to the front.
                        onCustomMixes(listOf(mix.copy(layers = snapshot)) + settings.customMixes.filterNot { it.name == mix.name })
                    }
                    pendingMixUpdate = null
                },
            )
        }
        pendingMixDelete?.let { mix ->
            DeleteMixDialog(
                mixName = mix.name,
                onDismiss = { pendingMixDelete = null },
                onConfirm = {
                    onCustomMixes(settings.customMixes.filterNot { it.name == mix.name })
                    pendingMixDelete = null
                },
            )
        }
        AnimatedVisibility(
            visible = showSettings,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
        ) {
            Column(Modifier.fillMaxSize().background(tokens.background).systemBarsPadding()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showSettings = false }) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.settings_back_cd), tint = tokens.textPrimary)
                    }
                    ProtoText(stringResource(R.string.settings_title), 20, FontWeight.SemiBold)
                }
                SettingsContent(
                    settings = settings,
                    onParticlesEnabled = onParticlesEnabled,
                    onDynamicColors = onDynamicColors,
                    onWarmth = onWarmth,
                    onWarmthPreview = { w -> binder?.engine?.setWarmth(w) },
                    onFadeSeconds = onFadeSeconds,
                    onTimerFadeSeconds = onTimerFadeSeconds,
                    onRequestAudioFocus = onRequestAudioFocus,
                    onThemePreference = onThemePreference,
                    onStartupScreen = onStartupScreen,
                    onTimerPresets = onTimerPresets,
                    onLanguageTag = onLanguageTag,
                    onOpenLicenses = { showLicenses = true },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        AnimatedVisibility(
            visible = showLicenses,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
        ) {
            LicensesScreen(onBack = { showLicenses = false })
        }
        if (whatsNewVisible && !whatsNewDismissed) {
            WhatsNewDialog(
                onDismiss = {
                    whatsNewDismissed = true
                    onWhatsNewDismiss()
                },
            )
        } else if (ratePromptVisible && ratePromptReady && homeIdle && !whatsNewDismissed) {
            RatePromptDialog(
                showFeedback = BuildConfig.SHOW_FEEDBACK_CTA,
                message = stringResource(R.string.rate_prompt_message, BuildConfig.STORE_NAME),
                rateLabel = stringResource(R.string.rate_prompt_cta),
                onRate = { openStoreRating(context) },
                onFeedback = { openUrl(context, FEEDBACK_URL) },
                onDonate = { openUrl(context, SUPPORT_URL) },
                onDismiss = onRatePromptDismiss,
            )
        }
    }
}

/** A kind of sound on the home screen: filled, with a count, once the mix has some of it. */
@Composable
private fun TypeCircle(type: SoundType, onColor: Color, levels: Map<String, Float>, onClick: () -> Unit) {
    val tokens = LocalMetiqColors.current
    val count = type.ids.count { it in levels }
    val on = count > 0
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.TopCenter) {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp)
                    .size(108.dp)
                    .border(1.5.dp, if (on) onColor else tokens.textSecondary.copy(alpha = 0.4f), CircleShape)
                    .padding(5.dp)
                    .clip(CircleShape)
                    .background(if (on) onColor else tokens.foreground)
                    .clickable(role = Role.Button, onClick = onClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    type.icon,
                    contentDescription = type.label(),
                    tint = if (on) tokens.onType else tokens.textPrimary,
                    modifier = Modifier.size(34.dp),
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (on) onColor else tokens.foreground)
                    .border(2.dp, tokens.foreground, CircleShape)
                    .padding(horizontal = if (on) 12.dp else 5.dp, vertical = 5.dp),
            ) {
                ProtoText(
                    when {
                        on -> pluralStringResource(R.plurals.sounds_on, count, count)
                        type.ids.isEmpty() -> stringResource(R.string.sound_add)
                        else -> stringResource(R.string.sound_off)
                    },
                    12,
                    FontWeight.Medium,
                    if (on) tokens.onType else tokens.textSecondary,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        ProtoText(type.label(), 15, FontWeight.Medium)
    }
}

@Composable
private fun TimerPill(remainingSeconds: Long?, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val tokens = LocalMetiqColors.current
    Row(
        modifier = modifier
            .alpha(if (enabled) 1f else tokens.disabledAlpha)
            .clip(CircleShape)
            .background(tokens.raised)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Outlined.Timer, stringResource(R.string.timer_label), tint = tokens.textPrimary, modifier = Modifier.size(20.dp))
        if (remainingSeconds != null) ProtoText(formatTimerClock(remainingSeconds), 15, FontWeight.Medium)
    }
}

@Composable
private fun MixCardPanel(
    playback: MixPlayback,
    mixes: List<CustomMix>,
    activeName: String?,
    onOpen: () -> Unit,
    onToggle: (CustomMix) -> Unit,
    onDelete: (CustomMix) -> Unit,
) {
    val tokens = LocalMetiqColors.current
    val hasSounds = playback.levels.isNotEmpty()
    val showPause = hasSounds && playback.playing
    val mixScroll = rememberScrollState()
    // A mix just saved goes first: bring it into view.
    LaunchedEffect(mixes.firstOrNull()?.name) { mixScroll.animateScrollTo(0) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(tokens.raised)
            .padding(vertical = 14.dp),
    ) {
        Row(Modifier.padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .alpha(if (hasSounds) 1f else tokens.disabledAlpha)
                    .clip(CircleShape)
                    .background(tokens.brand)
                    .clickable(enabled = hasSounds, role = Role.Button, onClick = playback::togglePlayPause),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (showPause) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    stringResource(if (showPause) R.string.mix_panel_pause_cd else R.string.mix_panel_play_cd),
                    tint = tokens.onBrand,
                    modifier = Modifier.size(28.dp),
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClickLabel = stringResource(R.string.mix_panel_open_cd), role = Role.Button, onClick = onOpen)
                    .padding(start = 8.dp, top = 6.dp, bottom = 6.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) { NowPlayingText(playback.levels, playback.playing, activeName) }
                Spacer(Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Outlined.FormatListBulleted, null, tint = tokens.textPrimary)
            }
        }
        if (mixes.isNotEmpty()) {
            ProtoText(
                stringResource(R.string.mixes_title),
                13,
                color = tokens.textSecondary,
                modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 8.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(mixScroll).padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                mixes.forEach { mix ->
                    val active = mix.name == activeName
                    val color = if (active) tokens.onAccent else tokens.textPrimary
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(CircleShape)
                            .background(if (active) tokens.accent else tokens.subtleFill),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .toggleable(value = active, role = Role.Switch) { onToggle(mix) }
                                .padding(start = 14.dp, end = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) { ProtoText(mix.name, 14, FontWeight.Medium, color, maxLines = 1) }
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(40.dp)
                                .clickable(role = Role.Button) { onDelete(mix) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Outlined.Delete,
                                stringResource(R.string.mix_delete_named_cd, mix.name),
                                tint = color.copy(alpha = 0.6f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimerDrawer(timer: SleepTimerState, presetsSeconds: List<Long>, onDismiss: () -> Unit) {
    MetiqSheet(onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().imePadding().padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            ProtoText(stringResource(R.string.timer_label), 20, FontWeight.SemiBold)
            SleepTimer(state = timer, presetsSeconds = presetsSeconds)
            TimerStartStopButton(state = timer)
        }
    }
}

private data class ParticleLayer(val color: Color, val count: Int, val seed: Long)

/**
 * Flow-field dots behind a tab's list, one layer per playing sound, tinted like its orb.
 * The last layers are kept while fading out so the dots don't vanish the instant playback stops.
 */
@Composable
private fun MixParticles(levels: Map<String, Float>, visible: Boolean, modifier: Modifier = Modifier) {
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = PARTICLE_FADE_MS),
        label = "particleFade",
    )
    var layers by remember { mutableStateOf(emptyList<ParticleLayer>()) }
    if (visible && levels.isNotEmpty()) {
        val perLayer = (PARTICLE_TOTAL / levels.size).coerceAtLeast(1)
        layers = levels.keys.sorted().map { id ->
            ParticleLayer(color = soundAccentFor(id), count = perLayer, seed = id.hashCode().toLong())
        }
    }
    if (alpha > 0f) {
        Box(modifier = modifier) {
            layers.forEach { layer ->
                ParticleField(
                    color = layer.color,
                    count = layer.count,
                    seed = layer.seed,
                    intensity = alpha,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
