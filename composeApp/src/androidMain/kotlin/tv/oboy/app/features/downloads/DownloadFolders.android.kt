package tv.oboy.app.features.downloads

import tv.oboy.app.core.tv.DeviceMode
import android.content.Context
import android.os.Environment
import java.io.File

internal actual object DownloadFolders {
    private var appContext: Context? = null
    private const val PREFS = "oboy_download_folder"
    private const val KEY = "folder"
    const val PRIVATE = "private"
    const val CUSTOM = "custom:"

    fun init(context: Context) { appContext = context.applicationContext }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun privateDir(context: Context) = File(context.filesDir, "downloads")

    /** Folders the app can write to without extra permissions, one per storage volume. */
    @Suppress("DEPRECATION")
    private fun mediaDirs(context: Context): List<File> =
        context.externalMediaDirs.orEmpty().filterNotNull()
            .filter { runCatching { Environment.getExternalStorageState(it) == Environment.MEDIA_MOUNTED }.getOrDefault(false) }

    fun directory(context: Context): File {
        val id = prefs(context).getString(KEY, PRIVATE) ?: PRIVATE
        val dirs = mediaDirs(context)
        if (id.startsWith(CUSTOM)) {
            val custom = File(id.removePrefix(CUSTOM))
            if ((custom.exists() || custom.mkdirs()) && custom.canWrite()) return custom
        }
        val chosen = id.removePrefix("media:").toIntOrNull()?.let { dirs.getOrNull(it) }
        return (chosen?.let { File(it, "Downloads") } ?: privateDir(context)).apply { mkdirs() }
    }

    /** Every folder a finished download might be in, for finding older downloads by name. */
    fun allDirectories(context: Context): List<File> =
        listOf(privateDir(context)) + mediaDirs(context).map { File(it, "Downloads") } +
            listOfNotNull(prefs(context).getString(KEY, null)?.takeIf { it.startsWith(CUSTOM) }?.let { File(it.removePrefix(CUSTOM)) })

    actual fun options(): List<DownloadFolderOption> {
        val context = appContext ?: return emptyList()
        val dirs = mediaDirs(context)
        return buildList {
            add(DownloadFolderOption(PRIVATE, "Inside the app", "Hidden from other apps. Removed if you uninstall Oboy TV."))
            dirs.forEachIndexed { i, dir ->
                val removable = runCatching { Environment.isExternalStorageRemovable(dir) }.getOrDefault(i > 0)
                add(
                    DownloadFolderOption(
                        "media:$i",
                        if (DeviceMode.isTv) (if (removable) "USB drive or card" else "This TV") else if (removable) "SD card" else "Phone storage",
                        "Visible to other apps: ${File(dir, "Downloads").absolutePath}",
                    ),
                )
            }
            val selected = prefs(context).getString(KEY, PRIVATE) ?: PRIVATE
            if (selected.startsWith(CUSTOM)) {
                add(DownloadFolderOption(selected, "Your folder", selected.removePrefix(CUSTOM)))
            }
        }
    }

    actual fun selectedId(): String = appContext?.let { prefs(it).getString(KEY, PRIVATE) } ?: PRIVATE

    actual fun select(id: String) {
        appContext?.let { prefs(it).edit().putString(KEY, id).apply() }
    }
}
