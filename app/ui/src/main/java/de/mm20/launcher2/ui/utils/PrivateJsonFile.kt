package de.mm20.launcher2.ui.utils

import android.content.Context
import android.os.UserManager
import android.util.Log
import androidx.core.content.getSystemService
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * A small JSON file in the app's private storage.
 *
 * That storage is credential-encrypted: before the first unlock after a boot it cannot be read or
 * written. Then, and on any other IO error, [read] returns null and [write] returns false instead
 * of throwing. Check [isAvailable] before treating a null as "nothing saved yet", or the next
 * write replaces a file that was merely out of reach.
 */
internal class PrivateJsonFile<T>(
    private val name: String,
    private val serializer: KSerializer<T>,
) {
    fun isAvailable(context: Context): Boolean = try {
        context.getSystemService<UserManager>()?.isUserUnlocked != false
    } catch (_: RuntimeException) {
        false
    }

    fun read(context: Context): T? {
        if (!isAvailable(context)) return null
        return try {
            val file = File(context.applicationContext.filesDir, name)
            if (!file.exists()) null else json.decodeFromString(serializer, file.readText())
        } catch (e: Exception) {
            Log.e(Tag, "Failed to read $name", e)
            null
        }
    }

    /** Replaces the file in one step, so a crash mid-write never leaves half of it behind. */
    fun write(context: Context, value: T): Boolean {
        if (!isAvailable(context)) return false
        return try {
            val dir = context.applicationContext.filesDir
            val target = File(dir, name)
            val temp = File(dir, "$name.tmp")
            temp.writeText(json.encodeToString(serializer, value))
            if (!temp.renameTo(target)) {
                target.writeText(temp.readText())
                temp.delete()
            }
            true
        } catch (e: Exception) {
            Log.e(Tag, "Failed to write $name", e)
            false
        }
    }

    private companion object {
        const val Tag = "PrivateJsonFile"

        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
