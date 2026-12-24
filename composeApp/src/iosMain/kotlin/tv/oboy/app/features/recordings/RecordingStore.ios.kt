package tv.oboy.app.features.recordings

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSFileSize
import platform.Foundation.NSHomeDirectory
import platform.Foundation.NSLocale
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.timeIntervalSince1970
import tv.oboy.app.core.platform.fileAddress

/** Recordings go to the app's own folder, which the Files app shows under On My iPhone, Oboy TV. */
@OptIn(ExperimentalForeignApi::class)
internal actual object RecordingStore {
    private val extensions = setOf("ts", "mkv", "mp4")

    actual fun folderPath(): String {
        val path = "${NSHomeDirectory()}/Documents/Recordings"
        NSFileManager.defaultManager.createDirectoryAtPath(path, true, null, null)
        return path
    }

    actual fun customFolder(): String? = null
    actual fun setCustomFolder(path: String?) {}

    actual fun newRecordingPath(channel: String): String {
        val stamp = NSDateFormatter().apply {
            locale = NSLocale(localeIdentifier = "en_US_POSIX")
            dateFormat = "yyyy-MM-dd HH.mm"
        }.stringFromDate(NSDate())
        val safe = channel.replace(Regex("""[\\/:*?"<>|]"""), " ").replace(Regex("\\s+"), " ").trim().take(60).ifEmpty { "Channel" }
        return "${folderPath()}/$safe $stamp.ts"
    }

    actual fun list(): List<RecordingFile> {
        val files = NSFileManager.defaultManager
        val folder = folderPath()
        return files.contentsOfDirectoryAtPath(folder, null).orEmpty().filterIsInstance<String>()
            .filter { it.substringAfterLast('.', "").lowercase() in extensions }
            .map { name ->
                val attributes = files.attributesOfItemAtPath("$folder/$name", null)
                RecordingFile(
                    name = name.substringBeforeLast('.'),
                    path = fileAddress("$folder/$name"),
                    sizeBytes = (attributes?.get(NSFileSize) as? NSNumber)?.longLongValue ?: 0L,
                    modifiedMs = ((attributes?.get(NSFileModificationDate) as? NSDate)?.timeIntervalSince1970 ?: 0.0).times(1000).toLong(),
                )
            }
            .sortedByDescending { it.modifiedMs }
    }

    actual fun delete(path: String): Boolean {
        val file = if (path.startsWith("file:")) NSURL.URLWithString(path)?.path ?: return false else path
        return NSFileManager.defaultManager.removeItemAtPath(file, null)
    }

    actual fun nowMs(): Long = kotlin.time.Clock.System.now().toEpochMilliseconds()
}
