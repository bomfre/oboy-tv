package tv.oboy.app.core.platform

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.GZIPInputStream

internal actual object OboyFiles {
    private var context: Context? = null

    fun initialize(context: Context) { this.context = context.applicationContext }

    fun requireContext(): Context = checkNotNull(context) { "OboyFiles not initialised" }

    actual fun gunzip(bytes: ByteArray): ByteArray {
        if (bytes.size < 2 || bytes[0] != 0x1f.toByte() || bytes[1] != 0x8b.toByte()) return bytes
        return GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
    }

    actual fun writeCacheFile(name: String, bytes: ByteArray): String {
        val dir = File(requireContext().cacheDir, "oboy").apply { mkdirs() }
        val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)
        val file = File(dir, safe)
        file.writeBytes(bytes)
        return Uri.fromFile(file).toString()
    }

    actual fun writeAppFile(folder: String, name: String, bytes: ByteArray): String {
        val dir = File(requireContext().filesDir, folder.replace(Regex("[^A-Za-z0-9._-]"), "_")).apply { mkdirs() }
        val file = File(dir, name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80))
        file.writeBytes(bytes)
        return Uri.fromFile(file).toString()
    }

    actual fun readAppFile(folder: String, name: String): ByteArray? = runCatching {
        val dir = File(requireContext().filesDir, folder.replace(Regex("[^A-Za-z0-9._-]"), "_"))
        File(dir, name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)).takeIf { it.isFile }?.readBytes()
    }.getOrNull()

    actual fun hasAllFilesAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager()
        else requireContext().checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED

    actual fun requestAllFilesAccess() {
        val ctx = requireContext()
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${ctx.packageName}"))
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(intent) }.onFailure {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

@androidx.compose.runtime.Composable
internal actual fun rememberFolderPicker(onPicked: (String?) -> Unit): () -> Unit {
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> onPicked(uri?.let(::treeUriToPath)) }
    return { launcher.launch(null) }
}

@androidx.compose.runtime.Composable
internal actual fun rememberImagePicker(onPicked: (ByteArray?) -> Unit): () -> Unit {
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.GetContent(),
    ) { uri ->
        val bytes = uri?.let { u ->
            runCatching { OboyFiles.requireContext().contentResolver.openInputStream(u)?.use { it.readBytes() } }.getOrNull()
        }
        onPicked(bytes)
    }
    return { launcher.launch("image/*") }
}

/** "primary:Movies/TV" becomes /storage/emulated/0/Movies/TV; an SD card id becomes /storage/<id>/... */
internal fun treeUriToPath(uri: Uri): String? {
    val id = runCatching { android.provider.DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return null
    val volume = id.substringBefore(':')
    val rest = id.substringAfter(':', "")
    val root = when {
        volume.equals("primary", ignoreCase = true) -> Environment.getExternalStorageDirectory().absolutePath
        volume.startsWith("raw") -> return rest.ifEmpty { null }
        else -> "/storage/$volume"
    }
    return if (rest.isEmpty()) root else "$root/$rest"
}
