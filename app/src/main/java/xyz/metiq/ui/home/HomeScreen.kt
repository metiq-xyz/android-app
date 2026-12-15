package xyz.metiq.ui.home

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import xyz.metiq.BuildConfig
import xyz.metiq.CustomMix
import xyz.metiq.DEFAULT_SETTINGS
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
import xyz.metiq.ui.theme.Inter
import xyz.metiq.ui.theme.LocalMetiqColors
import xyz.metiq.ui.theme.MetiqTheme

private const val PARTICLE_FADE_MS = 400
private const val PARTICLE_TOTAL = 90
private const val RATE_PROMPT_DELAY_MS = 1500L
internal val TAB_CARD_MARGIN: Dp = 8.dp
private val CONTENT_HORIZONTAL_PADDING: Dp = 20.dp
private val ROW_SPACING: Dp = 12.dp
private val PRESETS_BOTTOM_PADDING: Dp = 20.dp
private val FAB_INSET: Dp = 6.dp
private val FAB_SPACING: Dp = 8.dp
private val FAB_HEIGHT: Dp = 56.dp

private val CARD_HEADER_HEIGHT: Dp = 72.dp

// Lets the last row scroll clear of both FABs.
private val FAB_CLEARANCE: Dp = FAB_HEIGHT * 2 + FAB_SPACING + FAB_INSET + 16.dp

private enum class HomeTab { NOISE, AMBIENT, SETTINGS }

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
    onVolumeDragLearned: () -> Unit,
    onTimerPresets: (List<Long>) -> Unit,
    onCustomMixes: (List<CustomMix>) -> Unit,
    onLanguageTag: (String?) -> Unit,
    ratePromptVisible: Boolean = false,
    onRatePromptDismiss: () -> Unit = {},
    whatsNewVisible: Boolean = false,
    onWhatsNewDismiss: () -> Unit = {},
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val tokens = LocalMetiqColors.current
    val scope = rememberCoroutineScope()
    var showLicenses by remember { mutableStateOf(false) }
    val pagerState = rememberPagerState(
        initialPage = when (settings.startupScreen) {
            StartupScreen.NOISE -> HomeTab.NOISE
            StartupScreen.AMBIENT -> HomeTab.AMBIENT
        }.ordinal,
        pageCount = { HomeTab.entries.size },
    )
    val tab = HomeTab.entries[pagerState.currentPage]
    var showSaveMixDialog by remember { mutableStateOf(false) }
    var pendingMixDelete by remember { mutableStateOf<CustomMix?>(null) }
    var showTimerSheet by remember { mutableStateOf(false) }
    var showBinauralSheet by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var ratePromptReady by remember { mutableStateOf(false) }
    // One dialog per launch is enough: the rate prompt waits for the next one.
    var whatsNewDismissed by rememberSaveable { mutableStateOf(false) }
    val playback = rememberMixPlayback(
        savedBinauralBand = settings.binauralBand,
        binauralVolume = settings.binauralVolume,
        onBinauralBand = onBinauralBand,
        onBinauralVolume = onBinauralVolume,
    )
    val binder = playback.binder
    val timer = rememberSleepTimerState(
        onStart = { seconds -> binder?.startSleepTimer(seconds) },
        onCancel = { binder?.cancelSleepTimer() },
    )

    LaunchedEffect(Unit) {
        delay(RATE_PROMPT_DELAY_MS)
        ratePromptReady = true
    }

    LaunchedEffect(binder) {
        val b = binder ?: return@LaunchedEffect
        // The service owns the countdown; when it ends it stops playback, and MixPlayback
        // clears the levels from the resulting idle state.
        b.timerRemainingSeconds.collect { remaining ->
            if (remaining != null) timer.syncFromService(remaining) else if (timer.running) timer.reset()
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

    val quickMixes = settings.customMixes.map { it.name } +
            PREMADE_MIXES.map { stringResource(it.labelRes) }
    val quickMixLayers = settings.customMixes.map { it.layers } + PREMADE_MIXES.map { it.layers }
    val ambientLevels = playback.ambientLevels()
    val activeQuickMixes = quickMixLayers.indices.filter { mixMatches(ambientLevels, quickMixLayers[it]) }.toSet()
    val mixEmpty = playback.levels.isEmpty()
    val saveEnabled = ambientLevels.isNotEmpty() && activeQuickMixes.isEmpty() &&
            settings.customMixes.size < MAX_CUSTOM_MIXES

    LaunchedEffect(mixEmpty) {
        if (mixEmpty) timer.reset()
    }

    val mixTitle = activeQuickMixes.minOrNull()?.let { quickMixes[it] }
    val nowPlaying = mixLabel(playback.levels, mixTitle)

    LaunchedEffect(binder, nowPlaying) {
        binder?.setActiveLabel(nowPlaying)
    }

    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val particlesOn = settings.particlesEnabled && playback.playing &&
            lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    val noiseLevels = playback.levels.filterKeys { it in NOISE_IDS }
    val timerFabVisible = (!mixEmpty && playback.playing) || timer.running

    BackHandler(enabled = showLicenses) { showLicenses = false }
    BackHandler(enabled = !showLicenses && tab != HomeTab.NOISE) {
        scope.launch { pagerState.animateScrollToPage(HomeTab.NOISE.ordinal) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures { focusManager.clearFocus() }
            },
    ) {
        Scaffold(
            containerColor = tokens.background,
            bottomBar = {
                val playingTabs: Map<HomeTab, Color> = buildMap {
                    if (playback.playing) {
                        noiseLevels.keys.firstOrNull()?.let { put(HomeTab.NOISE, noiseTabAccent(it)) }
                        if (ambientLevels.isNotEmpty()) put(HomeTab.AMBIENT, tokens.ambientSeawaves)
                    }
                }
                MetiqBottomBar(
                    selected = tab,
                    onSelect = { scope.launch { pagerState.animateScrollToPage(it.ordinal) } },
                    playingTabs = playingTabs,
                )
            },
            floatingActionButton = {
                AnimatedVisibility(
                    visible = !showLicenses && tab != HomeTab.SETTINGS,
                    enter = scaleIn() + fadeIn(),
                    exit = scaleOut() + fadeOut(),
                ) {
                    Column(
                        modifier = Modifier
                            .padding(end = FAB_INSET, bottom = FAB_INSET),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(FAB_SPACING),
                    ) {
                        AnimatedVisibility(
                            visible = timerFabVisible,
                            enter = scaleIn() + fadeIn(),
                            exit = scaleOut() + fadeOut(),
                        ) {
                            TimerFab(
                                remainingSeconds = timer.remainingSeconds.takeIf { timer.running },
                                onClick = { showTimerSheet = true },
                            )
                        }
                        BinauralFab(
                            bandId = playback.levels.keys.firstOrNull { it in BINAURAL_BAND_IDS },
                            onClick = { showBinauralSheet = true },
                        )
                    }
                }
            },
        ) { padding ->
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = HomeTab.entries.size - 1,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
            ) { page ->
                when (HomeTab.entries[page]) {
                    HomeTab.NOISE -> TabCard(
                        onHelp = { showHelp = true },
                        particles = {
                            MixParticles(
                                levels = noiseLevels,
                                visible = particlesOn && tab == HomeTab.NOISE && noiseLevels.isNotEmpty(),
                                modifier = Modifier.matchParentSize(),
                            )
                        },
                    ) {
                        NoiseOrbGrid(
                            levels = playback.levels,
                            onToggle = playback::toggle,
                        )
                    }

                    HomeTab.AMBIENT -> TabCard(
                        onHelp = { showHelp = true },
                        particles = {
                            MixParticles(
                                levels = ambientLevels,
                                visible = particlesOn && tab == HomeTab.AMBIENT && ambientLevels.isNotEmpty(),
                                modifier = Modifier.matchParentSize(),
                            )
                        },
                        header = {
                            MixPresets(
                                customMixes = settings.customMixes,
                                activeMix = ambientLevels,
                                onApply = playback::applyMix,
                                onStop = playback::stopAmbient,
                                onDelete = { pendingMixDelete = it },
                                saveEnabled = saveEnabled,
                                onSave = { showSaveMixDialog = true },
                                horizontalPadding = CONTENT_HORIZONTAL_PADDING,
                                modifier = Modifier.padding(bottom = PRESETS_BOTTOM_PADDING),
                            )
                        },
                    ) {
                        AmbientOrbGrid(
                            levels = playback.levels,
                            onToggle = playback::toggle,
                            onLevel = playback::setLevel,
                            onLevelSettled = playback::settleLevel,
                            dragLearned = settings.volumeDragLearned,
                            onDragLearned = onVolumeDragLearned,
                        )
                    }

                    HomeTab.SETTINGS -> Column(modifier = Modifier.fillMaxSize()) {
                        Text(
                            text = stringResource(R.string.settings_title),
                            color = tokens.textPrimary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp, bottom = 4.dp),
                            textAlign = TextAlign.Center,
                            style = TextStyle(
                                fontFamily = Inter,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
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
            }
        }
        val nothingElseOpen = !showLicenses && !showTimerSheet && !showBinauralSheet &&
                !showSaveMixDialog && !showHelp && pendingMixDelete == null
        if (whatsNewVisible && !whatsNewDismissed) {
            WhatsNewDialog(
                onDismiss = {
                    whatsNewDismissed = true
                    onWhatsNewDismiss()
                },
            )
        } else if (ratePromptVisible && ratePromptReady && !whatsNewDismissed && nothingElseOpen) {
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
        if (showHelp) {
            HelpDialog(onDismiss = { showHelp = false })
        }
        if (showBinauralSheet) {
            BinauralSheet(
                levels = playback.levels,
                onToggle = playback::toggle,
                onLevel = playback::setLevel,
                onLevelSettled = playback::settleLevel,
                dragLearned = settings.volumeDragLearned,
                onDragLearned = onVolumeDragLearned,
                onDismiss = { showBinauralSheet = false },
            )
        }
        if (showTimerSheet) {
            TimerSheet(
                state = timer,
                presetsSeconds = settings.timerPresetsSeconds,
                onDismiss = { showTimerSheet = false },
            )
        }
        if (showSaveMixDialog) {
            SaveMixDialog(
                onDismiss = { showSaveMixDialog = false },
                onSave = { name ->
                    val snapshot = playback.ambientLevels().filterValues { it > 0f }
                    if (snapshot.isNotEmpty()) {
                        val others = settings.customMixes
                            .filterNot { it.name.equals(name, ignoreCase = true) }
                        onCustomMixes((others + CustomMix(name, snapshot)).take(MAX_CUSTOM_MIXES))
                    }
                    showSaveMixDialog = false
                },
            )
        }
        pendingMixDelete?.let { mix ->
            DeleteMixDialog(
                mixName = mix.name,
                onDismiss = { pendingMixDelete = null },
                onConfirm = {
                    onCustomMixes(settings.customMixes - mix)
                    pendingMixDelete = null
                },
            )
        }
        AnimatedVisibility(
            visible = showLicenses,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
        ) {
            LicensesScreen(onBack = { showLicenses = false })
        }
    }
}

/**
 * Rounded card behind the Noise and Ambient tabs: logo, help, particles and a scrolling list. The
 * optional [header] scrolls with the list but spans the full card width.
 */
@Composable
private fun TabCard(
    onHelp: () -> Unit,
    particles: @Composable BoxScope.() -> Unit,
    header: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = LocalMetiqColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(TAB_CARD_MARGIN)
            .clip(RoundedCornerShape(32.dp))
            .background(tokens.foreground),
    ) {
        particles()
        Image(
            painter = painterResource(R.drawable.logo_metiq),
            contentDescription = stringResource(R.string.app_name),
            colorFilter = ColorFilter.tint(tokens.logo),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 20.dp)
                .height(32.dp),
        )
        IconButton(
            onClick = onHelp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                // Centered on the logo.
                .padding(top = 12.dp, end = 12.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                contentDescription = stringResource(R.string.help_cd),
                tint = tokens.textPrimary,
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = CARD_HEADER_HEIGHT)
                .verticalScroll(rememberScrollState())
                .centeredAboveFabs(),
        ) {
            header?.invoke()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = CONTENT_HORIZONTAL_PADDING),
                verticalArrangement = Arrangement.spacedBy(ROW_SPACING),
                content = content,
            )
        }
    }
}

/**
 * Centers a scrolling list in the card, and moves it up only when the FABs would cover its end.
 * Lists that don't fit get room to scroll clear of them.
 */
private fun Modifier.centeredAboveFabs(): Modifier = layout { measurable, constraints ->
    val list = measurable.measure(constraints.copy(minHeight = 0))
    val viewport = constraints.minHeight
    val clearance = FAB_CLEARANCE.roundToPx()
    val height = maxOf(viewport, list.height + clearance)
    // The header takes up the same room above the viewport.
    val centered = (viewport - CARD_HEADER_HEIGHT.roundToPx() - list.height) / 2
    layout(list.width, height) {
        list.place(0, centered.coerceIn(0, height - clearance - list.height))
    }
}

@Composable
private fun noiseTabAccent(id: String): Color =
    if (id == "white") LocalMetiqColors.current.textPrimary else noiseColorFor(id)

@Composable
private fun MetiqBottomBar(
    selected: HomeTab,
    onSelect: (HomeTab) -> Unit,
    playingTabs: Map<HomeTab, Color>,
) {
    val tokens = LocalMetiqColors.current
    val itemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = tokens.background,
        selectedTextColor = tokens.textPrimary,
        unselectedIconColor = tokens.textSecondary,
        unselectedTextColor = tokens.textSecondary,
        indicatorColor = tokens.textPrimary,
    )
    val items = listOf(
        Triple(HomeTab.NOISE, Icons.Outlined.GraphicEq, R.string.category_noise),
        Triple(HomeTab.AMBIENT, Icons.Outlined.Waves, R.string.category_ambient),
        Triple(HomeTab.SETTINGS, Icons.Outlined.Settings, R.string.settings_title),
    )
    NavigationBar(containerColor = tokens.background) {
        items.forEach { (homeTab, icon, labelRes) ->
            NavigationBarItem(
                selected = selected == homeTab,
                onClick = { onSelect(homeTab) },
                icon = { TabIcon(icon, playingTabs[homeTab]) },
                label = { Text(stringResource(labelRes), fontFamily = Inter) },
                colors = itemColors,
            )
        }
    }
}

/** Tab icon with a pulsing dot, tinted like the sound, while that tab's sound is playing. */
@Composable
private fun TabIcon(vector: ImageVector, playingAccent: Color?) {
    Box {
        Icon(vector, contentDescription = null)
        if (playingAccent != null) {
            val pulse by rememberInfiniteTransition(label = "playingDot")
                .animateFloat(
                    initialValue = 0.4f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
                    label = "playingDotAlpha",
                )
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp, y = (-2).dp)
                    .size(6.dp)
                    .graphicsLayer { alpha = pulse }
                    .background(playingAccent, CircleShape)
            )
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
    val tokens = LocalMetiqColors.current
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = PARTICLE_FADE_MS),
        label = "particleFade",
    )
    var layers by remember { mutableStateOf(emptyList<ParticleLayer>()) }
    if (visible && levels.isNotEmpty()) {
        val perLayer = (PARTICLE_TOTAL / levels.size).coerceAtLeast(1)
        layers = levels.keys.sorted().map { id ->
            val color = when {
                id == "white" -> tokens.textPrimary
                id in NOISE_IDS -> noiseColorFor(id)
                else -> lerp(ambientAccentFor(id), tokens.accentHighlight, 0.40f)
            }
            ParticleLayer(color = color, count = perLayer, seed = id.hashCode().toLong())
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

@Preview(name = "Home · Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Home · Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO)
@Composable
private fun HomeScreenPreview() {
    MetiqTheme(darkTheme = isSystemInDarkTheme()) {
        HomeScreen(
            settings = DEFAULT_SETTINGS,
            onParticlesEnabled = {},
            onDynamicColors = {},
            onWarmth = {},
            onFadeSeconds = {},
            onTimerFadeSeconds = {},
            onRequestAudioFocus = {},
            onThemePreference = {},
            onStartupScreen = {},
            onBinauralVolume = {},
            onBinauralBand = {},
            onVolumeDragLearned = {},
            onTimerPresets = {},
            onCustomMixes = {},
            onLanguageTag = {},
        )
    }
}
