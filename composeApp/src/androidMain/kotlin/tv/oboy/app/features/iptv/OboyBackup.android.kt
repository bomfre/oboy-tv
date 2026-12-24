package tv.oboy.app.features.iptv

import java.io.File
import tv.oboy.app.core.ui.OboyToastController
import tv.oboy.app.core.platform.systemPickerOr
import tv.oboy.app.core.platform.rememberFileBrowser
import tv.oboy.app.core.platform.Browse
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun rememberTextFileSaver(onResult: (Result<Unit>) -> Unit): (fileName: String, text: String) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<String?>(null) }
    var toSave by remember { mutableStateOf<Pair<String, String>?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val text = pending
        pending = null
        if (uri == null || text == null) return@rememberLauncherForActivityResult
        onResult(runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(text.encodeToByteArray()) }
                ?: error("Couldn't write the file.")
        })
    }
    val browser = rememberFileBrowser(Browse.Folder("Save the backup in")) { folder ->
        val (name, text) = toSave ?: return@rememberFileBrowser
        toSave = null
        onResult(runCatching {
            val file = generateSequence(1) { it + 1 }
                .map { n -> File(folder, if (n == 1) name else name.replace(".json", "-$n.json")) }
                .first { !it.exists() }
            file.writeText(text)
            OboyToastController.show("Saved as ${file.path}", 5000L)
        })
    }
    return { name, text ->
        pending = text
        toSave = name to text
        systemPickerOr(browser) { launcher.launch(name) }
    }
}
