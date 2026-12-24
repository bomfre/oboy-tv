package tv.oboy.app.features.iptv

import tv.oboy.app.core.platform.systemPickerOr
import tv.oboy.app.core.platform.rememberFileBrowser
import tv.oboy.app.core.platform.Browse
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun rememberTextFileImporter(onResult: (Result<String>) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        onResult(runCatching {
            context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                ?: error("Couldn't open the file.")
        })
    }
    val browser = rememberFileBrowser(Browse.OneFile("Choose the file", setOf("json", "txt"))) { file ->
        onResult(runCatching { file.readText() })
    }
    return { systemPickerOr(browser) { launcher.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")) } }
}
