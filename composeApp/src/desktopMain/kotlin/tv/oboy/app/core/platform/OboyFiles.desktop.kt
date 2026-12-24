package tv.oboy.app.core.platform

import androidx.compose.runtime.Composable
import tv.oboy.app.desktop.DesktopContext
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.GZIPInputStream

internal actual object OboyFiles {
    actual fun gunzip(bytes: ByteArray): ByteArray {
        if (bytes.size < 2 || bytes[0] != 0x1f.toByte() || bytes[1] != 0x8b.toByte()) return bytes
        return GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
    }

    actual fun writeCacheFile(name: String, bytes: ByteArray): String {
        val dir = File(DesktopContext.cacheDir, "oboy").apply { mkdirs() }
        val file = File(dir, name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80))
        file.writeBytes(bytes)
        return file.toURI().toString()
    }

    actual fun writeAppFile(folder: String, name: String, bytes: ByteArray): String {
        val dir = File(DesktopContext.filesDir, folder.replace(Regex("[^A-Za-z0-9._-]"), "_")).apply { mkdirs() }
        val file = File(dir, name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80))
        file.writeBytes(bytes)
        return file.toURI().toString()
    }

    actual fun readAppFile(folder: String, name: String): ByteArray? = runCatching {
        val dir = File(DesktopContext.filesDir, folder.replace(Regex("[^A-Za-z0-9._-]"), "_"))
        File(dir, name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)).takeIf { it.isFile }?.readBytes()
    }.getOrNull()

    actual fun hasAllFilesAccess(): Boolean = true
}

@Composable
internal actual fun rememberFolderPicker(onPicked: (String?) -> Unit): () -> Unit = {
    tv.oboy.app.desktop.DesktopDialogs.chooseFolder { folder -> if (folder != null) onPicked(folder.absolutePath) }
}

@Composable
internal actual fun rememberImagePicker(onPicked: (ByteArray?) -> Unit): () -> Unit = {
    tv.oboy.app.desktop.DesktopDialogs.openFile("Choose a picture") { f -> onPicked(f?.let { runCatching { it.readBytes() }.getOrNull() }) }
}

@androidx.compose.runtime.Composable
internal actual fun rememberStorageAccessRequest(onResult: (Boolean) -> Unit): () -> Unit = { onResult(true) }
