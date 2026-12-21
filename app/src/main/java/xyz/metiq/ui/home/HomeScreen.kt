package xyz.metiq.ui.home

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Hearing
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import kotlinx.coroutines.Job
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
private val CARD_HEADER_HEIGHT: Dp = 72.dp
private val LIST_BOTTOM_PADDING: Dp = 20.dp

private enum class HomeTab { NOISE, AMBIENT, BINAURAL, SETTINGS }

private const val EXPAND_ANIM_MS = 380

// The dock copy is gone by the time the expanded dock is about 60% of the way up.
private const val DOCK_FADE_SPEED = 1.6f
private const val PANEL_FADE_SPEED = 4f
private const val CONTENT_FADE_DELAY = 0.35f

// A drag released faster than this opens or closes the expanded dock whatever its position.
private val SETTLE_VELOCITY: Dp = 600.dp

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
            StartupScreen.NOISE, StartupScreen.MIXES -> HomeTab.NOISE
            StartupScreen.AMBIENT -> HomeTab.AMBIENT
            StartupScreen.BINAURAL -> HomeTab.BINAURAL
        }.ordinal,
        pageCount = { HomeTab.entries.size },
    )
    val tab = HomeTab.entries[pagerState.currentPage]
    var showSaveMixDialog by remember { mutableStateOf(false) }
    var pendingMixDelete by remember { mutableStateOf<CustomMix?>(null) }
    // The expanded dock's open section, or null while it's collapsed.
    var expanded by rememberSaveable {
        mutableStateOf(if (settings.startupScreen == StartupScreen.MIXES) DockSection.MIXES else null)
    }
    // The sounds the expanded dock shows: set on open and when a mix is applied, so a sound turned
    // off there keeps its orb.
    var expandedIds by remember { mutableStateOf(emptyList<String>()) }
    // The name of the mix the current one last matched; Update writes changes back to it.
    var baseName by remember { mutableStateOf<String?>(null) }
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

    val activeMix = settings.customMixes.firstOrNull { mixMatches(playback.levels, it.layers) }
    val ambientLevels = playback.levels.filterKeys { it in AMBIENT_IDS }
    val mixEmpty = playback.levels.isEmpty()
    val saveEnabled = !mixEmpty && activeMix == null &&
            settings.customMixes.size < MAX_CUSTOM_MIXES

    val baseMix = settings.customMixes.firstOrNull { it.name == baseName }

    LaunchedEffect(activeMix?.name, mixEmpty) {
        if (activeMix != null) baseName = activeMix.name else if (mixEmpty) baseName = null
    }

    // How far the expanded dock is open, 0 to 1: animated by expand/collapse, or following a drag
    // on the dock (up) or on the expanded dock (down).
    var openProgress by remember { mutableFloatStateOf(if (expanded != null) 1f else 0f) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    // Kept while closing, so the expanded dock still knows its section on the way down.
    var shownSection by remember { mutableStateOf(expanded ?: DockSection.MIX) }

    fun settle(open: Boolean, velocity: Float? = null) {
        settleJob?.cancel()
        settleJob = scope.launch {
            animate(
                initialValue = openProgress,
                targetValue = if (open) 1f else 0f,
                initialVelocity = velocity ?: 0f,
                animationSpec = if (velocity == null) {
                    tween(EXPAND_ANIM_MS, easing = FastOutSlowInEasing)
                } else {
                    spring(stiffness = Spring.StiffnessMediumLow)
                },
            ) { value, _ -> openProgress = value.coerceIn(0f, 1f) }
        }
    }

    fun expand(section: DockSection) {
        if (expanded == null && openProgress == 0f) expandedIds = soundIds(playback.levels)
        expanded = section
        shownSection = section
        settle(open = true)
    }

    fun collapse() {
        expanded = null
        settle(open = false)
    }

    fun applyMix(mix: CustomMix) {
        playback.applyMix(mix.layers)
        expandedIds = soundIds(normalizeMix(mix.layers))
        baseName = mix.name
    }

    fun updateBase() {
        val name = baseMix?.name ?: return
        val levels = normalizeMix(playback.levels)
        onCustomMixes(settings.customMixes.map { if (it.name == name) it.copy(layers = levels) else it })
    }

    LaunchedEffect(mixEmpty) {
        if (mixEmpty) timer.reset()
    }

    val mixTitle = activeMix?.name
    val nowPlaying = mixLabel(playback.levels, mixTitle)

    LaunchedEffect(binder, nowPlaying) {
        binder?.setActiveLabel(nowPlaying)
    }

    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val particlesOn = settings.particlesEnabled && playback.playing &&
            lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    val noiseLevels = playback.levels.filterKeys { it in NOISE_IDS }
    val binauralLevels = playback.levels.filterKeys { it in BINAURAL_BAND_IDS }

    BackHandler(enabled = showLicenses) { showLicenses = false }
    BackHandler(enabled = expanded != null) { collapse() }
    BackHandler(enabled = !showLicenses && expanded == null && tab != HomeTab.NOISE) {
        scope.launch { pagerState.animateScrollToPage(HomeTab.NOISE.ordinal) }
    }

    // Where the dock sits, so the expanded dock can grow out of it. Also how far a drag has to
    // travel to open or close it all the way.
    var dockTop by remember { mutableFloatStateOf(0f) }
    val settleVelocity = with(LocalDensity.current) { SETTLE_VELOCITY.toPx() }

    fun dragBy(deltaY: Float) {
        if (dockTop <= 0f) return
        settleJob?.cancel()
        if (expanded == null && openProgress == 0f) {
            expandedIds = soundIds(playback.levels)
            shownSection = DockSection.MIX
        }
        openProgress = (openProgress - deltaY / dockTop).coerceIn(0f, 1f)
    }

    // velocityY in px/s, positive downwards.
    fun release(velocityY: Float) {
        val open = when {
            velocityY < -settleVelocity -> true
            velocityY > settleVelocity -> false
            else -> openProgress > 0.5f
        }
        if (open && expanded == null) expanded = shownSection
        if (!open) expanded = null
        settle(open, velocity = if (dockTop > 0f) -velocityY / dockTop else 0f)
    }

    val dockDragState = rememberDraggableState(::dragBy)
    val dragModifier = Modifier.draggable(
        state = dockDragState,
        orientation = Orientation.Vertical,
        onDragStopped = { release(it) },
    )
    val dock: @Composable (Modifier) -> Unit = { modifier ->
        MixDock(
            levels = playback.levels,
            playing = playback.playing,
            mixTitle = mixTitle,
            unsaved = !mixEmpty && activeMix == null,
            saveEnabled = saveEnabled,
            timerRemainingSeconds = timer.remainingSeconds.takeIf { timer.running },
            onTimer = { expand(DockSection.TIMER) },
            onSave = { showSaveMixDialog = true },
            onMixes = { expand(DockSection.MIXES) },
            onPlayPause = playback::togglePlayPause,
            onOpen = { expand(DockSection.MIX) },
            modifier = modifier.then(dragModifier),
        )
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
                        binauralLevels.keys.firstOrNull()?.let {
                            put(HomeTab.BINAURAL, lerp(binauralAccentFor(it), tokens.accentHighlight, 0.40f))
                        }
                    }
                }
                Column(modifier = Modifier.background(tokens.background)) {
                    // Hidden while the expanded dock is up, even partly: its copy riding on top of the
                    // expanded dock stands in for it. Still takes the drag that opens it.
                    dock(
                        Modifier
                            .onGloballyPositioned { dockTop = it.positionInRoot().y }
                            .graphicsLayer { alpha = if (openProgress > 0f) 0f else 1f },
                    )
                    MetiqBottomBar(
                        selected = tab,
                        onSelect = { scope.launch { pagerState.animateScrollToPage(it.ordinal) } },
                        playingTabs = playingTabs,
                    )
                }
            },
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                HorizontalPager(
                    state = pagerState,
                    beyondViewportPageCount = HomeTab.entries.size - 1,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    when (HomeTab.entries[page]) {
                        HomeTab.NOISE -> TabCard(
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
                                onLevel = playback::setLevel,
                                onLevelSettled = playback::settleLevel,
                                dragLearned = settings.volumeDragLearned,
                                onDragLearned = onVolumeDragLearned,
                            )
                        }

                        HomeTab.AMBIENT -> TabCard(
                            particles = {
                                MixParticles(
                                    levels = ambientLevels,
                                    visible = particlesOn && tab == HomeTab.AMBIENT && ambientLevels.isNotEmpty(),
                                    modifier = Modifier.matchParentSize(),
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

                        HomeTab.BINAURAL -> TabCard(
                            particles = {
                                MixParticles(
                                    levels = binauralLevels,
                                    visible = particlesOn && tab == HomeTab.BINAURAL && binauralLevels.isNotEmpty(),
                                    modifier = Modifier.matchParentSize(),
                                )
                            },
                        ) {
                            SheetNotice(
                                icon = Icons.Outlined.Headphones,
                                text = stringResource(R.string.binaural_headphone_notice),
                            )
                            BinauralOrbGrid(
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
                                bottomPadding = DOCK_FADE_HEIGHT,
                            )
                        }
                    }
                }
                // Every page leaves this much room at its bottom, so the fade only shows over content
                // scrolling under it.
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(DOCK_FADE_HEIGHT)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, tokens.background))),
                )
            }
        }
        val nothingElseOpen = !showLicenses && expanded == null &&
                !showSaveMixDialog && pendingMixDelete == null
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
        if (showSaveMixDialog) {
            SaveMixDialog(
                onDismiss = { showSaveMixDialog = false },
                onSave = { name ->
                    val snapshot = normalizeMix(playback.levels)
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
                    onCustomMixes(settings.customMixes.filterNot { it.name == mix.name })
                    pendingMixDelete = null
                },
            )
        }
        if (expanded != null || openProgress > 0f) {
            // The screen rises from the dock's top edge with a copy of the dock riding on top of it and
            // fading out. Its background comes in first, hiding the tab behind, and its content follows
            // once the dock copy is mostly gone.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { translationY = dockTop * (1f - openProgress) },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            drawRect(tokens.background, alpha = (openProgress * PANEL_FADE_SPEED).coerceAtMost(1f))
                        }
                        .graphicsLayer {
                            alpha = ((openProgress - CONTENT_FADE_DELAY) / (1f - CONTENT_FADE_DELAY)).coerceIn(0f, 1f)
                        },
                ) {
                    ExpandedDock(
                        section = shownSection,
                        mixTitle = mixTitle,
                        playing = playback.playing,
                        onPlayPause = playback::togglePlayPause,
                        onCollapse = ::collapse,
                        headerModifier = dragModifier,
                        // Also whatever plays now, for sounds that came back after it opened (e.g. at launch).
                        mixIds = soundIds((expandedIds + playback.levels.keys).associateWith { 0f }),
                        levels = playback.levels,
                        onToggle = playback::toggle,
                        onLevel = playback::setLevel,
                        onLevelSettled = playback::settleLevel,
                        saveEnabled = saveEnabled,
                        onSave = { showSaveMixDialog = true },
                        updateName = baseMix?.name?.takeIf { activeMix == null && !mixEmpty },
                        onUpdate = ::updateBase,
                        timer = timer,
                        timerPresetsSeconds = settings.timerPresetsSeconds,
                        mixes = settings.customMixes,
                        activeName = activeMix?.name,
                        onApply = {
                            applyMix(it)
                            collapse()
                        },
                        onEdit = ::applyMix,
                        onDelete = { pendingMixDelete = it },
                    )
                }
                if (openProgress < 1f) {
                    dock(Modifier.graphicsLayer { alpha = (1f - openProgress * DOCK_FADE_SPEED).coerceAtLeast(0f) })
                }
            }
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

/** Rounded card behind the sound tabs: logo, particles and a scrolling list. */
@Composable
private fun TabCard(
    particles: @Composable BoxScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = LocalMetiqColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = TAB_CARD_MARGIN, top = TAB_CARD_MARGIN, end = TAB_CARD_MARGIN, bottom = DOCK_FADE_HEIGHT)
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = CARD_HEADER_HEIGHT)
                .verticalScroll(rememberScrollState())
                .centeredInCard(),
        ) {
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
 * Centers a scrolling list in the card, below the logo. Lists that don't fit keep a little room
 * under their last row.
 */
private fun Modifier.centeredInCard(): Modifier = layout { measurable, constraints ->
    val list = measurable.measure(constraints.copy(minHeight = 0))
    val viewport = constraints.minHeight
    val clearance = LIST_BOTTOM_PADDING.roundToPx()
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
        Triple(HomeTab.BINAURAL, Icons.Outlined.Hearing, R.string.category_binaural),
        Triple(HomeTab.SETTINGS, Icons.Outlined.Settings, R.string.settings_title),
    )
    // Same height as the dock above it; the system bar inset goes below, outside the 72dp.
    NavigationBar(
        containerColor = tokens.background,
        windowInsets = WindowInsets(0),
        modifier = Modifier
            .windowInsetsPadding(NavigationBarDefaults.windowInsets)
            .height(DOCK_HEIGHT),
    ) {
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
