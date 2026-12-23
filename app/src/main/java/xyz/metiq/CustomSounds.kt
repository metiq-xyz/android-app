package xyz.metiq

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.mutableStateListOf
import androidx.core.content.edit
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import xyz.metiq.audio.FileLoop

data class CustomSound(val id: String, val name: String)

/**
 * The user's own audio files, copied into the app so they keep playing if the original goes away.
 * Kept out of backups: a few recordings would go over Android's backup limit.
 */
object CustomSounds {
    const val ID_PREFIX = "custom_"
    const val MAX_NAME_LENGTH = 40

    val sounds = mutableStateListOf<CustomSound>()

    private fun prefs(context: Context) = context.getSharedPreferences("custom_sounds", Context.MODE_PRIVATE)

    fun file(context: Context, id: String) = File(File(context.noBackupFilesDir, "custom"), id)

    fun load(context: Context) {
        sounds.clear()
        prefs(context).getString("order", "").orEmpty().split(',').filter { it.isNotEmpty() }.forEach { id ->
            val name = prefs(context).getString(id, null)
            if (name != null && file(context, id).isFile) sounds += CustomSound(id, name)
        }
    }

    private fun persist(context: Context) = prefs(context).edit {
        clear()
        putString("order", sounds.joinToString(",") { it.id })
        sounds.forEach { putString(it.id, it.name) }
    }

    /** Copies [uri] in and checks that it plays. Returns null when it doesn't. Call on the main thread. */
    suspend fun add(context: Context, uri: Uri): CustomSound? {
        val sound = withContext(Dispatchers.IO) {
            val id = ID_PREFIX + UUID.randomUUID().toString().replace("-", "")
            val file = file(context, id)
            runCatching {
                file.parentFile?.mkdirs()
                context.contentResolver.openInputStream(uri)!!.use { input -> file.outputStream().use(input::copyTo) }
                FileLoop(file).use { loop ->
                    var tries = 0
                    while (loop.next() == null) check(++tries < 200) { "Nothing decoded" }
                }
                CustomSound(id, displayName(context, uri))
            }.onFailure { file.delete() }.getOrNull()
        } ?: return null
        sounds += sound
        persist(context)
        return sound
    }

    fun rename(context: Context, id: String, name: String) {
        val index = sounds.indexOfFirst { it.id == id }
        if (index < 0) return
        sounds[index] = sounds[index].copy(name = name)
        persist(context)
    }

    fun remove(context: Context, id: String) {
        sounds.removeAll { it.id == id }
        persist(context)
        file(context, id).delete()
    }

    private fun displayName(context: Context, uri: Uri): String {
        val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
        return name?.substringBeforeLast('.')?.replace('_', ' ')?.trim()?.take(MAX_NAME_LENGTH)
            ?.ifEmpty { null } ?: context.getString(R.string.custom_default_name)
    }
}
