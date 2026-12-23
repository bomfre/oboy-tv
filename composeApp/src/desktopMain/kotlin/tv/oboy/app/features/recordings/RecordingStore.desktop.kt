package tv.oboy.app.features.recordings

import tv.oboy.app.desktop.DesktopContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal actual object RecordingStore {
    private val prefs get() = DesktopContext.getSharedPreferences("oboy_recordings")

    private fun defaultFolder(): File = File(File(System.getProperty("user.home"), "Videos").takeIf { it.isDirectory }
        ?: File(System.getProperty("user.home"), "Movies").takeIf { it.isDirectory }
        ?: File(System.getProperty("user.home")), "Oboy TV Recordings")

    private fun folder(): File {
        val custom = customFolder()?.let(::File)?.takeIf { (it.exists() || it.mkdirs()) && it.canWrite() }
        return (custom ?: defaultFolder()).apply { mkdirs() }
    }

    actual fun folderPath(): String = folder().absolutePath
    actual fun customFolder(): String? = prefs.getString("folder", null)
    actual fun setCustomFolder(path: String?) { prefs.edit().putString("folder", path).apply() }

    actual fun newRecordingPath(channel: String): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH.mm", Locale.US).format(Date())
        val safe = channel.replace(Regex("""[\\/:*?"<>|]"""), " ").replace(Regex("\\s+"), " ").trim().take(60).ifEmpty { "Channel" }
        return File(folder(), "$safe $stamp.ts").absolutePath
    }

    actual fun list(): List<RecordingFile> =
        listOf(folder(), defaultFolder()).distinctBy { it.absolutePath }
            .flatMap { d -> d.listFiles().orEmpty().filter { it.isFile && it.extension.lowercase() in setOf("ts", "mkv", "mp4") } }
            .distinctBy { it.absolutePath }
            .map { RecordingFile(it.nameWithoutExtension, it.toURI().toString(), it.length(), it.lastModified()) }
            .sortedByDescending { it.modifiedMs }

    actual fun delete(path: String): Boolean = runCatching { File(java.net.URI(path)).delete() }.getOrElse { File(path).delete() }
    actual fun nowMs(): Long = System.currentTimeMillis()
}
