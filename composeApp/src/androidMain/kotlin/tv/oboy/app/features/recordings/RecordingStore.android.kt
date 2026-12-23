package tv.oboy.app.features.recordings

import android.content.Context
import android.net.Uri
import android.os.Environment
import tv.oboy.app.core.platform.OboyFiles
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal actual object RecordingStore {
    private const val PREFS = "oboy_recordings"
    private const val KEY = "folder"

    private val context: Context get() = OboyFiles.requireContext()
    private fun prefs() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Visible in file managers and needs no permission. */
    @Suppress("DEPRECATION")
    private fun defaultFolder(): File =
        File(context.externalMediaDirs.firstOrNull { it != null } ?: context.filesDir, "Recordings")

    private fun folder(): File {
        val custom = customFolder()?.let(::File)
        val usable = custom?.takeIf { (it.exists() || it.mkdirs()) && it.canWrite() }
        return (usable ?: defaultFolder()).apply { mkdirs() }
    }

    actual fun folderPath(): String = folder().absolutePath

    actual fun customFolder(): String? = prefs().getString(KEY, null)

    actual fun setCustomFolder(path: String?) {
        prefs().edit().putString(KEY, path).apply()
    }

    actual fun newRecordingPath(channel: String): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH.mm", Locale.US).format(Date())
        val safe = channel.replace(Regex("""[\\/:*?"<>|]"""), " ").replace(Regex("\\s+"), " ").trim().take(60).ifEmpty { "Channel" }
        return File(folder(), "$safe $stamp.ts").absolutePath
    }

    actual fun list(): List<RecordingFile> {
        val dirs = listOfNotNull(folder(), defaultFolder()).distinctBy { it.absolutePath }
        return dirs.flatMap { d -> d.listFiles().orEmpty().filter { it.isFile && it.extension.lowercase() in setOf("ts", "mkv", "mp4") } }
            .distinctBy { it.absolutePath }
            .map { RecordingFile(it.nameWithoutExtension, Uri.fromFile(it).toString(), it.length(), it.lastModified()) }
            .sortedByDescending { it.modifiedMs }
    }

    actual fun delete(path: String): Boolean = runCatching { File(Uri.parse(path).path ?: path).delete() }.getOrDefault(false)

    actual fun nowMs(): Long = System.currentTimeMillis()
}
