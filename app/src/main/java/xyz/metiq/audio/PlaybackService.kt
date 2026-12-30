package xyz.metiq.audio

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Binder
import android.os.IBinder
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import xyz.metiq.R
import xyz.metiq.SavedSession

@OptIn(markerClass = [UnstableApi::class])
class PlaybackService : MediaSessionService() {
    private lateinit var engine: AudioEngine
    private lateinit var player: EnginePlayer
    private var session: MediaSession? = null
    private lateinit var audioManager: AudioManager
    private lateinit var focusRequest: AudioFocusRequest
    private var focusHeld = false

    @Volatile
    private var requestFocusEnabled = false

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timerJob: Job? = null
    private val timerRemainingSeconds = MutableStateFlow<Long?>(null)
    private lateinit var savedSession: SavedSession

    // Set while the app is being swiped away: everything stops, but what was on stays saved.
    private var closing = false

    inner class EngineBinder : Binder() {
        val engine: AudioEngine get() = this@PlaybackService.engine
        val timerRemainingSeconds: StateFlow<Long?>
            get() = this@PlaybackService.timerRemainingSeconds

        /** The mix to come back to when nothing is loaded. */
        val savedMix: Map<String, Float> get() = savedSession.mix
        fun saveMix(mix: Map<String, Float>) {
            if (!closing) savedSession.mix = mix
        }

        /** Tells the service that the app is open (again). */
        fun onAppAttached() {
            closing = false
        }
        fun setActiveLabel(label: String?) {
            this@PlaybackService.player.setActiveLabel(label)
        }
        fun requestAudioFocusNow(): Boolean = this@PlaybackService.requestAudioFocus()
        fun setRequestAudioFocus(enabled: Boolean) =
            this@PlaybackService.setRequestAudioFocus(enabled)
        fun startSleepTimer(seconds: Long) = this@PlaybackService.startSleepTimer(seconds)
        fun cancelSleepTimer() = this@PlaybackService.cancelSleepTimer()
    }

    private val engineBinder = EngineBinder()
    
    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                hardStop()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                player.notifyPausedExternally()
            }
        }
    }


    private val noisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                player.notifyPausedExternally()
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_IDLE) {
                abandonAudioFocus()
                stopForeground(Service.STOP_FOREGROUND_REMOVE)
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) requestAudioFocus()
        }
    }

    override fun onCreate() {
        super.onCreate()
        engine = AudioEngine(this)
        val artwork = resources.openRawResource(R.raw.notification_artwork).use { it.readBytes() }
        player = EnginePlayer(engine, mainLooper, artwork)
        player.addListener(playerListener)
        session = MediaSession.Builder(this, player).build()

        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attrs)
            .setAcceptsDelayedFocusGain(false)
            .setWillPauseWhenDucked(false)
            .setOnAudioFocusChangeListener(focusChangeListener)
            .build()
        ContextCompat.registerReceiver(
            this,
            noisyReceiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_EXPORTED,
        )

        PcmStore.preloadAll(this)

        savedSession = SavedSession(this)
        savedSession.timerEndMillis?.let { end ->
            // Rounded up, like the countdown itself. One that ended in the meantime is just cleared.
            startSleepTimer((end - System.currentTimeMillis() + 999L) / 1000L)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onBind(intent: Intent?): IBinder? {
        if (intent?.action == ENGINE_BIND_ACTION) return engineBinder
        return super.onBind(intent)
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        closing = true
        hardStop()
        super.onTaskRemoved(rootIntent)
        stopSelf()
    }

    override fun onDestroy() {
        unregisterReceiver(noisyReceiver)
        serviceScope.cancel()
        abandonAudioFocus()
        session?.run {
            player.removeListener(playerListener)
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private fun startSleepTimer(seconds: Long) {
        timerJob?.cancel()
        if (seconds <= 0L) {
            timerRemainingSeconds.value = null
            savedSession.timerEndMillis = null
            return
        }
        timerRemainingSeconds.value = seconds
        savedSession.timerEndMillis = System.currentTimeMillis() + seconds * 1000L
        timerJob = serviceScope.launch {
            val deadline = SystemClock.elapsedRealtime() + seconds * 1000L
            while (true) {
                val leftMs = deadline - SystemClock.elapsedRealtime()
                if (leftMs <= 0L) break
                timerRemainingSeconds.value = (leftMs + 999L) / 1000L
                delay(minOf(1000L, leftMs))
            }
            engine.stopAllTimerFade()
            player.setActiveLabel(null)
            player.stop()
            timerRemainingSeconds.value = null
            savedSession.timerEndMillis = null
        }
    }

    private fun cancelSleepTimer() {
        timerJob?.cancel()
        timerJob = null
        timerRemainingSeconds.value = null
        if (!closing) savedSession.timerEndMillis = null
    }

    private fun hardStop() {
        cancelSleepTimer()
        engine.release()
        player.setActiveLabel(null)
        player.notifyStopped()
        abandonAudioFocus()
        stopForeground(Service.STOP_FOREGROUND_REMOVE)
    }

    private fun requestAudioFocus(): Boolean {
        if (!requestFocusEnabled) return true
        if (focusHeld) return true
        val result = audioManager.requestAudioFocus(focusRequest)
        focusHeld = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return focusHeld
    }

    private fun abandonAudioFocus() {
        if (!focusHeld) return
        audioManager.abandonAudioFocusRequest(focusRequest)
        focusHeld = false
    }

    private fun setRequestAudioFocus(enabled: Boolean) {
        if (requestFocusEnabled == enabled) return
        requestFocusEnabled = enabled
        if (enabled) {
            if (engine.activeLayerIds().isNotEmpty()) requestAudioFocus()
        } else {
            abandonAudioFocus()
        }
    }

    companion object {
        const val ENGINE_BIND_ACTION = "xyz.metiq.audio.ENGINE"
    }
}
