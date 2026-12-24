package tv.oboy.app.core.platform

internal actual object OboyFiles {
    actual fun gunzip(bytes: ByteArray): ByteArray = bytes
    actual fun writeCacheFile(name: String, bytes: ByteArray): String = error("Not available on iOS yet")
    actual fun writeAppFile(folder: String, name: String, bytes: ByteArray): String = error("Not available on iOS yet")
    actual fun readAppFile(folder: String, name: String): ByteArray? = null
    actual fun hasAllFilesAccess(): Boolean = true
}

@androidx.compose.runtime.Composable
internal actual fun rememberFolderPicker(onPicked: (String?) -> Unit): () -> Unit = { onPicked(null) }

@androidx.compose.runtime.Composable
internal actual fun rememberImagePicker(onPicked: (ByteArray?) -> Unit): () -> Unit = { onPicked(null) }

@androidx.compose.runtime.Composable
internal actual fun rememberStorageAccessRequest(onResult: (Boolean) -> Unit): () -> Unit = { onResult(true) }
