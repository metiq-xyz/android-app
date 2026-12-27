package xyz.metiq.ui.home

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import java.io.File
import xyz.metiq.CustomSounds
import xyz.metiq.DEFAULT_SETTINGS
import xyz.metiq.R
import xyz.metiq.audio.PlaybackService

// Noise starts in full. The ambient recordings are about 6 dB louder, so starting them at half
// matches the two and leaves headroom for layering.
private const val NOISE_LEVEL = 1f
private const val SECOND_NOISE_LEVEL = 0.5f
private const val DEFAULT_AMBIENT_LEVEL = 0.5f

@Stable
internal class MixPlayback(private val customFile: (String) -> File) {
    val levels = mutableStateMapOf<String, Float>()

    var binder by mutableStateOf<PlaybackService.EngineBinder?>(null)
        private set
    var playing by mutableStateOf(false)
        private set
    private var controller: MediaController? = null

    internal var binauralDefaultVolume = DEFAULT_SETTINGS.binauralVolume
    internal var onBinauralBand: (String) -> Unit = {}
    internal var onBinauralVolume: (Float) -> Unit = {}

    /** Starts or stops a sound. While paused, tapping one that's already picked resumes playback. */
    fun toggle(id: String) {
        if (id in levels) {
            if (playing) remove(id) else ensurePlaying()
        } else {
            val level = when {
                id in BINAURAL_BAND_IDS -> binauralDefaultVolume
                // A second noise at full level on top of the first would jump in loudness.
                id in NOISE_IDS && levels.keys.any { it in NOISE_IDS } -> SECOND_NOISE_LEVEL
                else -> defaultLevel(id)
            }
            add(id, level)
        }
    }

    /** Takes a sound out of the mix, playing or paused. */
    fun drop(id: String) = remove(id)

    fun setLevel(id: String, level: Float) {
        if (id !in levels) return
        levels[id] = level
        binder?.engine?.setLayerVolume(id, level)
    }

    fun settleLevel(id: String) {
        val level = levels[id] ?: return
        when {
            level <= 0f -> remove(id)
            id in BINAURAL_BAND_IDS -> onBinauralVolume(level)
        }
    }

    /** Replaces the whole mix (noise, ambient and binaural) with [mix]. */
    fun applyMix(mix: Map<String, Float>) {
        val valid = normalizeMix(mix)
        if (valid.isEmpty() || binder == null) return
        if (!mixMatches(levels, valid)) {
            levels.keys.filter { it !in valid }.forEach { remove(it, stopWhenEmpty = false) }
            valid.forEach { (id, level) -> if (id in levels) setLevel(id, level) else add(id, level) }
        }
        ensurePlaying()
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (levels.isEmpty()) return
        if (c.playWhenReady) {
            c.pause()
            playing = false
        } else {
            ensurePlaying()
        }
    }

    /** Removes every sound and stops playback. */
    fun clear() {
        if (levels.isEmpty()) return
        levels.keys.toList().forEach { remove(it, stopWhenEmpty = false) }
        controller?.stop()
        playing = false
    }

    private fun add(id: String, level: Float) {
        if (!load(id, level)) return
        levels[id] = level
        if (id in BINAURAL_BAND_IDS) onBinauralBand(id)
        ensurePlaying()
    }

    /** Gets a sound going in the engine, which ignores the ones it already has. */
    private fun load(id: String, level: Float): Boolean {
        val engine = binder?.engine ?: return false
        when (id) {
            in NOISE_IDS -> engine.startLayer(id, "audio/noise/$id.ogg", level, warmthEligible = true)
            in AMBIENT_IDS -> engine.startLayer(id, "audio/ambient/$id.ogg", level)
            in BINAURAL_BAND_IDS -> {
                val band = BINAURAL_BANDS.first { it.id == id }
                engine.startBinaural(id, band.carrierHz, band.beatHz, level)
            }

            in CUSTOM_IDS -> engine.startFileLayer(id, customFile(id), level)
            else -> return false
        }
        return true
    }

    private fun remove(id: String, stopWhenEmpty: Boolean = true) {
        levels.remove(id) ?: return
        binder?.engine?.stopLayer(id)
        if (stopWhenEmpty) stopIfEmpty()
    }

    private fun stopIfEmpty() {
        if (levels.isNotEmpty()) return
        controller?.stop()
        playing = false
    }

    private fun ensurePlaying() {
        val c = controller ?: return
        // A restored mix isn't in the engine until it's first played.
        levels.forEach { (id, level) -> load(id, level) }
        binder?.requestAudioFocusNow()
        if (!c.playWhenReady) c.play()
        playing = true
    }

    internal fun attach(bound: PlaybackService.EngineBinder) {
        binder = bound
        val engine = bound.engine
        val ids = engine.activeLayerIds()
        ids.filter { it !in levels }.forEach { levels[it] = engine.layerVolume(it) ?: defaultLevel(it) }
        // Nothing loaded: bring back the last mix, paused so that opening the app never makes a sound.
        if (levels.isEmpty()) levels.putAll(normalizeMix(bound.savedMix))
        bound.onAppAttached()
    }

    internal fun detach() {
        binder = null
    }

    internal fun attachController(c: MediaController?) {
        controller = c
        playing = c != null && isPlaying(c)
    }

    internal fun onPlayerChanged(c: Player) {
        playing = isPlaying(c)
    }

    private fun isPlaying(c: Player): Boolean =
        c.playWhenReady && c.playbackState != Player.STATE_IDLE

    internal fun onPlaybackStateChanged(state: Int) {
        if (
            state == Player.STATE_IDLE &&
            controller?.playWhenReady != true &&
            binder?.engine?.activeLayerIds()?.isEmpty() == true
        ) {
            levels.clear()
        }
    }

    private fun defaultLevel(id: String): Float = if (id in NOISE_IDS) NOISE_LEVEL else DEFAULT_AMBIENT_LEVEL

}

@Composable
internal fun rememberMixPlayback(
    binauralVolume: Float,
    onBinauralBand: (String) -> Unit,
    onBinauralVolume: (Float) -> Unit,
): MixPlayback {
    val context = LocalContext.current
    val appContext = context.applicationContext ?: context
    val playback = remember { MixPlayback { CustomSounds.file(appContext, it) } }
    SideEffect {
        playback.binauralDefaultVolume = binauralVolume
        playback.onBinauralBand = onBinauralBand
        playback.onBinauralVolume = onBinauralVolume
    }

    DisposableEffect(Unit) {
        var controllerFuture: ListenableFuture<MediaController>? = null
        var connectedController: MediaController? = null
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if (events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED)) {
                    playback.onPlaybackStateChanged(player.playbackState)
                }
                playback.onPlayerChanged(player)
            }
        }

        fun releaseController() {
            controllerFuture?.let { f ->
                if (connectedController == null) MediaController.releaseFuture(f)
            }
            controllerFuture = null
            connectedController?.removeListener(listener)
            connectedController?.release()
            connectedController = null
            playback.attachController(null)
        }

        fun connectController() {
            releaseController()
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            val future = MediaController.Builder(context, token).buildAsync()
            controllerFuture = future
            future.addListener({
                if (controllerFuture !== future) return@addListener // superseded by a reconnect
                val c = future.get()
                connectedController = c
                playback.attachController(c)
                c.addListener(listener)
            }, ContextCompat.getMainExecutor(context))
        }

        val conn = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, b: IBinder?) {
                playback.attach(b as PlaybackService.EngineBinder)
                connectController()
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                playback.detach()
            }
        }
        val bindIntent = Intent(context, PlaybackService::class.java)
            .setAction(PlaybackService.ENGINE_BIND_ACTION)
        context.bindService(bindIntent, conn, Context.BIND_AUTO_CREATE)

        onDispose {
            releaseController()
            context.unbindService(conn)
        }
    }
    return playback
}

/** Names of the playing sounds, in catalog order: noise color, ambient sounds, binaural band. */
@Composable
internal fun soundNames(levels: Map<String, Float>): List<String> = soundIds(levels).map { soundName(it) }

/** The sound ids in [levels], in catalog order: noise color, ambient sounds, binaural band. */
internal fun soundIds(levels: Map<String, Float>): List<String> =
    (NOISE_COLORS.map { it.id } + AMBIENT_SOUNDS.map { it.id } + BINAURAL_BANDS.map { it.id } + CUSTOM_IDS)
        .filter { it in levels }

/** A sound's name as the mix shows it: "Pink noise", "Rain", "Alpha binaural". */
@Composable
internal fun soundName(id: String): String {
    CustomSounds.sounds.firstOrNull { it.id == id }?.let { return it.name }
    NOISE_COLORS.firstOrNull { it.id == id }?.let { return stringResource(it.noiseTitleRes) }
    BINAURAL_BANDS.firstOrNull { it.id == id }?.let {
        return stringResource(R.string.binaural_noti_label, stringResource(it.labelRes))
    }
    return AMBIENT_SOUNDS.firstOrNull { it.id == id }?.let { stringResource(it.labelRes) } ?: id
}

/**
 * Notification label: the matching mix name, else the noise color, the ambient part (single
 * sound or "Your mix") and the binaural band, joined.
 */
@Composable
internal fun mixLabel(levels: Map<String, Float>, mixTitle: String?): String? {
    if (levels.isEmpty()) return null
    if (mixTitle != null) return mixTitle
    val names = soundNames(levels)
    return if (names.size > 3) stringResource(R.string.mix_now_playing) else names.joinToString(" + ")
}
