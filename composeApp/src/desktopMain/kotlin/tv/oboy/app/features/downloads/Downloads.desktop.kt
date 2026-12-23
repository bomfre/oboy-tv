package tv.oboy.app.features.downloads

import okhttp3.OkHttpClient
import okhttp3.Request
import tv.oboy.app.desktop.DesktopContext
import java.io.File
import java.io.RandomAccessFile
import java.net.URI
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

internal actual object DownloadFolders {
    private val prefs get() = DesktopContext.getSharedPreferences("oboy_download_folder")
    private const val DEFAULT = "default"

    private fun defaultDir(): File = File(File(System.getProperty("user.home"), "Downloads"), "Oboy TV")

    fun directory(): File {
        val id = selectedId()
        val custom = id.takeIf { it.startsWith("custom:") }?.removePrefix("custom:")?.let(::File)
            ?.takeIf { (it.exists() || it.mkdirs()) && it.canWrite() }
        return (custom ?: defaultDir()).apply { mkdirs() }
    }

    fun allDirectories(): List<File> = listOf(directory(), defaultDir()).distinctBy { it.absolutePath }

    actual fun options(): List<DownloadFolderOption> = buildList {
        add(DownloadFolderOption(DEFAULT, "Downloads folder", defaultDir().absolutePath))
        selectedId().takeIf { it.startsWith("custom:") }?.let { add(DownloadFolderOption(it, "Your folder", it.removePrefix("custom:"))) }
    }

    actual fun selectedId(): String = prefs.getString("folder", DEFAULT)?.let { if (it == "private") DEFAULT else it } ?: DEFAULT

    actual fun select(id: String) { prefs.edit().putString("folder", if (id == "private") DEFAULT else id).apply() }
}

internal actual class DownloadSubtitleStorage actual constructor(localVideoUri: String) {
    private val directory = File(File(URI(localVideoUri)).path + ".subtitles")

    actual fun read(fileName: String): String? = runCatching { file(fileName).readText() }.getOrNull()

    actual fun write(fileName: String, text: String) {
        check(directory.isDirectory || directory.mkdirs()) { "Cannot create subtitle directory" }
        val target = file(fileName)
        val tmp = File(directory, "$fileName.tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(target)) { target.delete(); tmp.renameTo(target) }
    }

    actual fun localFileUri(fileName: String): String? = file(fileName).takeIf { it.isFile }?.toURI()?.toString()

    actual fun remove() { directory.deleteRecursively() }

    private fun file(fileName: String): File {
        require(fileName.isNotBlank() && File(fileName).name == fileName && fileName != "." && fileName != "..")
        return File(directory, fileName)
    }
}

internal actual object DownloadsLiveStatusPlatform {
    actual fun onItemsChanged(items: List<DownloadItem>) {}
}

/** Plain HTTP downloads with resume, one thread each, into the chosen folder. */
internal actual object DownloadsPlatformDownloader {
    private val client by lazy {
        OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).followRedirects(true).build()
    }

    private fun partFile(name: String) = File(DownloadFolders.directory(), "$name.part")

    actual fun start(
        request: DownloadPlatformRequest,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
        onSuccess: (localFileUri: String, totalBytes: Long?) -> Unit,
        onFailure: (message: String) -> Unit,
        onPaused: () -> Unit,
    ): DownloadsTaskHandle {
        val cancelled = AtomicBoolean(false)
        val thread = Thread({
            val part = partFile(request.destinationFileName)
            val target = File(DownloadFolders.directory(), request.destinationFileName)
            try {
                val have = if (part.isFile) part.length() else 0L
                val builder = Request.Builder().url(request.sourceUrl)
                request.sourceHeaders.forEach { (k, v) -> builder.header(k, v) }
                if (have > 0) builder.header("Range", "bytes=$have-")
                client.newCall(builder.build()).execute().use { response ->
                    if (!response.isSuccessful) { onFailure("HTTP ${response.code}"); return@Thread }
                    val resumed = response.code == 206
                    val start = if (resumed) have else 0L
                    val bodyLength = response.body?.contentLength()?.takeIf { it >= 0 }
                    val total = bodyLength?.let { it + start }
                    RandomAccessFile(part, "rw").use { out ->
                        out.setLength(start)
                        out.seek(start)
                        val input = response.body!!.byteStream()
                        val buf = ByteArray(256 * 1024)
                        var done = start
                        var lastReport = 0L
                        while (true) {
                            if (cancelled.get()) { onPaused(); return@Thread }
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            val now = System.currentTimeMillis()
                            if (now - lastReport > 500) { lastReport = now; onProgress(done, total) }
                        }
                    }
                    if (target.exists()) target.delete()
                    if (!part.renameTo(target)) error("Couldn't move the finished file into place")
                    onSuccess(target.toURI().toString(), target.length())
                }
            } catch (e: Exception) {
                if (cancelled.get()) onPaused() else onFailure(e.message ?: "Download failed")
            }
        }, "oboy-download")
        thread.isDaemon = true
        thread.start()
        return object : DownloadsTaskHandle {
            override fun cancel() { cancelled.set(true) }
        }
    }

    actual fun restoreItem(item: DownloadItem): DownloadItem =
        if (item.status == DownloadStatus.Downloading) item.copy(status = DownloadStatus.Paused, errorMessage = null) else item

    actual fun removeFile(localFileUri: String?): Boolean {
        if (localFileUri.isNullOrBlank()) return false
        val file = runCatching { File(URI(localFileUri)) }.getOrNull() ?: return false
        DownloadSubtitleStorage(localFileUri).remove()
        return file.delete()
    }

    actual fun removePartialFile(destinationFileName: String): Boolean = partFile(destinationFileName).delete()

    actual fun resolveLocalFileUri(localFileUri: String?, destinationFileName: String): String? {
        localFileUri?.let { uri -> runCatching { File(URI(uri)) }.getOrNull()?.takeIf { it.isFile }?.let { return uri } }
        return DownloadFolders.allDirectories().map { File(it, destinationFileName) }.firstOrNull { it.isFile }?.toURI()?.toString()
    }

    actual fun openDownloadsDirectory(): Boolean =
        runCatching { java.awt.Desktop.getDesktop().open(DownloadFolders.directory()); true }.getOrDefault(false)
}
