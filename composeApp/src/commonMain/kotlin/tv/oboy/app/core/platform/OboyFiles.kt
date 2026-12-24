package tv.oboy.app.core.platform

/** Small file helpers the shared code needs: unpacking, cache files and the folders people pick. */
internal expect object OboyFiles {
    /** Unpacks gzip data; returns the bytes as they are when they aren't gzip. */
    fun gunzip(bytes: ByteArray): ByteArray

    /** Writes [bytes] to the app's cache and returns a file:// address for it. */
    fun writeCacheFile(name: String, bytes: ByteArray): String

    /** Writes [bytes] to the app's own long-lived storage under [folder] and returns a file:// address. */
    fun writeAppFile(folder: String, name: String, bytes: ByteArray): String

    /** Reads a file written with [writeAppFile]; null when it isn't there. */
    fun readAppFile(folder: String, name: String): ByteArray?

    /** True when the app may write to any folder the person picks. */
    fun hasAllFilesAccess(): Boolean
}

/** Asks the person to allow saving in any folder; gives true once they have. */
@androidx.compose.runtime.Composable
internal expect fun rememberStorageAccessRequest(onResult: (Boolean) -> Unit): () -> Unit

/** Opens the system folder picker; gives the folder's path, or null when it can't be used. */
@androidx.compose.runtime.Composable
internal expect fun rememberFolderPicker(onPicked: (String?) -> Unit): () -> Unit

/** Opens the system picture picker; gives the picture's bytes, or null when cancelled. */
@androidx.compose.runtime.Composable
internal expect fun rememberImagePicker(onPicked: (ByteArray?) -> Unit): () -> Unit
