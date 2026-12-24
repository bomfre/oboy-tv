package tv.oboy.app.features.player

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream

/**
 * Records live TV while ExoPlayer plays it: the bytes ExoPlayer already downloads are copied
 * into the recording file, so no second connection to the provider is opened. Works for MPEG-TS
 * streams and for HLS streams made of TS segments (playlists, keys and other files are skipped).
 */
internal object ExoStreamRecorder {
    @Volatile private var out: OutputStream? = null
    private val lock = Any()

    fun start(path: String): Boolean = synchronized(lock) {
        stopLocked()
        out = runCatching { BufferedOutputStream(FileOutputStream(File(path)), 256 * 1024) }.getOrNull()
        out != null
    }

    fun stop() = synchronized(lock) { stopLocked() }

    private fun stopLocked() {
        runCatching { out?.flush(); out?.close() }
        out = null
    }

    val isRecording: Boolean get() = out != null

    fun write(buffer: ByteArray, offset: Int, length: Int) {
        if (out == null) return
        synchronized(lock) {
            val stream = out ?: return
            runCatching { stream.write(buffer, offset, length) }.onFailure { stopLocked() }
        }
    }
}

@UnstableApi
internal class RecordingTeeDataSourceFactory(private val upstream: DataSource.Factory) : DataSource.Factory {
    override fun createDataSource(): DataSource = RecordingTeeDataSource(upstream.createDataSource())
}

@UnstableApi
private class RecordingTeeDataSource(private val upstream: DataSource) : DataSource {
    /** null = not decided yet (first bytes after open), true = copy, false = skip this file. */
    private var copy: Boolean? = null

    override fun addTransferListener(transferListener: TransferListener) = upstream.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long {
        val length = upstream.open(dataSpec)
        val path = dataSpec.uri.path.orEmpty().lowercase()
        val type = upstream.responseHeaders.entries
            .firstOrNull { it.key.equals("content-type", ignoreCase = true) }?.value?.firstOrNull().orEmpty().lowercase()
        val skip = path.endsWith(".m3u8") || path.endsWith(".m3u") || path.endsWith(".key") ||
            path.endsWith(".vtt") || path.endsWith(".srt") ||
            "mpegurl" in type || "json" in type || "xml" in type || type.startsWith("text/")
        copy = if (skip) false else null
        return length
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val read = upstream.read(buffer, offset, length)
        if (read > 0 && ExoStreamRecorder.isRecording) {
            if (copy == null) {
                // TS data starts with the 0x47 sync byte; anything else (MP4 parts, images) is skipped.
                copy = buffer[offset] == 0x47.toByte()
            }
            if (copy == true) ExoStreamRecorder.write(buffer, offset, read)
        } else if (read > 0 && copy == null) {
            copy = buffer[offset] == 0x47.toByte()
        }
        return read
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        copy = null
        upstream.close()
    }
}
