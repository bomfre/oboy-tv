package tv.oboy.app.features.recordings

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class RecordingFile(val name: String, val path: String, val sizeBytes: Long, val modifiedMs: Long)

data class ActiveRecording(val channel: String, val path: String, val startedMs: Long)

/** Where recordings are saved, and the files already there. */
internal expect object RecordingStore {
    /** The folder in use now, as a path. */
    fun folderPath(): String

    /** A person-chosen folder, or null for the default one. */
    fun customFolder(): String?
    fun setCustomFolder(path: String?)

    /** A new file path for a recording of [channel]; makes the folder when needed. */
    fun newRecordingPath(channel: String): String
    fun list(): List<RecordingFile>
    fun delete(path: String): Boolean
    fun nowMs(): Long
}

/** Live recording state shared by the player and the Recordings page. */
object Recordings {
    private val _active = MutableStateFlow<ActiveRecording?>(null)
    val active: StateFlow<ActiveRecording?> = _active.asStateFlow()

    private val _play = MutableSharedFlow<RecordingFile>(extraBufferCapacity = 1)
    val playRequests: SharedFlow<RecordingFile> = _play.asSharedFlow()

    fun play(file: RecordingFile) { _play.tryEmit(file) }

    internal fun started(channel: String, path: String) {
        _active.value = ActiveRecording(channel, path, RecordingStore.nowMs())
    }

    internal fun stopped() { _active.value = null }
}
