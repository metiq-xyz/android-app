package xyz.metiq

import android.content.Context
import androidx.core.content.edit

/**
 * The mix and sleep timer in use, kept so that they come back after the app is closed or killed.
 * Kept apart from the settings because the service and the UI both write it, and read it at once.
 */
class SavedSession(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("session", Context.MODE_PRIVATE)

    var mix: Map<String, Float>
        get() = decodeLayers(prefs.getString("mix", "").orEmpty())
        set(value) = prefs.edit { putString("mix", encodeLayers(value)) }

    /** When the sleep timer ends, in wall-clock time so that it holds across reboots. Null when off. */
    var timerEndMillis: Long?
        get() = prefs.getLong("timer_end", 0L).takeIf { it > 0L }
        set(value) = prefs.edit { if (value == null) remove("timer_end") else putLong("timer_end", value) }
}
