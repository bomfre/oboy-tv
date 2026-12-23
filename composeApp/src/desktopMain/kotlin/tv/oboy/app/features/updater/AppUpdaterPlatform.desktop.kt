package tv.oboy.app.features.updater

import java.awt.Desktop
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tv.oboy.app.features.servers.ServerStorage

/**
 * Desktop updates: the installer (MSI on Windows, DMG on Mac) is downloaded from the release and
 * opened. The person then finishes the install; the MSI upgrades the existing copy in place.
 */
actual object AppUpdaterPlatform {
    private val osName = System.getProperty("os.name").orEmpty().lowercase()
    private val arch = System.getProperty("os.arch").orEmpty().lowercase()
    private val isMac = osName.contains("mac")
    private val isWin = osName.contains("win")

    actual val isSupported: Boolean = isMac || isWin
    actual val isDebugBuild: Boolean = false

    actual fun getSupportedAbis(): List<String> = when {
        isWin -> listOf("Windows-x64.msi")
        isMac && (arch.contains("aarch64") || arch.contains("arm")) -> listOf("macOS-AppleSilicon.dmg")
        isMac -> listOf("macOS-Intel.dmg")
        else -> emptyList()
    }

    actual fun getIgnoredTag(): String? = ServerStorage.read("updater.ignored")

    actual fun setIgnoredTag(tag: String?) = ServerStorage.write("updater.ignored", tag)

    actual fun getUpdateChannel(): String? = ServerStorage.read("updater.channel")

    actual fun setUpdateChannel(channel: String) = ServerStorage.write("updater.channel", channel)

    actual fun deleteDownloadedApk(path: String) {
        runCatching { File(path).delete() }
    }

    actual suspend fun downloadApk(
        assetUrl: String,
        assetName: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(System.getProperty("java.io.tmpdir"), "OboyTV-update").apply { mkdirs() }
            val target = File(dir, assetName.substringAfterLast('/').ifBlank { "OboyTV-update" })
            var url = assetUrl
            var connection: HttpURLConnection
            var redirects = 0
            while (true) {
                connection = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "OboyTV")
                    connectTimeout = 20_000
                    readTimeout = 60_000
                }
                val code = connection.responseCode
                if (code in 300..399 && redirects < 8) {
                    url = connection.getHeaderField("Location") ?: error("Download redirect without a location")
                    connection.disconnect()
                    redirects++
                    continue
                }
                if (code !in 200..299) error("Download failed (HTTP $code)")
                break
            }
            val total = connection.contentLengthLong.takeIf { it > 0 }
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(256 * 1024)
                    var done = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        done += read
                        onProgress(done, total)
                    }
                }
            }
            target.absolutePath
        }
    }

    actual fun canRequestPackageInstalls(): Boolean = true

    actual fun openUnknownSourcesSettings() = Unit

    actual fun installDownloadedApk(path: String): Result<Unit> = runCatching {
        val file = File(path)
        require(file.exists()) { "The downloaded installer is missing." }
        when {
            isWin -> {
                ProcessBuilder("msiexec", "/i", file.absolutePath).start()
                // The installer replaces this copy; close so files are not in use.
                Thread {
                    Thread.sleep(1500)
                    kotlin.system.exitProcess(0)
                }.start()
            }
            isMac -> ProcessBuilder("open", file.absolutePath).start()
            else -> Desktop.getDesktop().open(file)
        }
    }
}
