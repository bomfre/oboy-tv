package tv.oboy.app.features.recordings

internal actual object RecordingStore {
    actual fun folderPath(): String = ""
    actual fun customFolder(): String? = null
    actual fun setCustomFolder(path: String?) {}
    actual fun newRecordingPath(channel: String): String = error("Recording isn't available on iOS yet")
    actual fun list(): List<RecordingFile> = emptyList()
    actual fun delete(path: String): Boolean = false
    actual fun nowMs(): Long = kotlin.time.Clock.System.now().toEpochMilliseconds()
}
