package tv.oboy.app.features.iptv

import androidx.compose.runtime.Composable
import tv.oboy.app.desktop.DesktopDialogs

@Composable
internal actual fun rememberTextFileImporter(onResult: (Result<String>) -> Unit): () -> Unit = {
    DesktopDialogs.openFile("Choose a file") { file ->
        if (file != null) onResult(runCatching { file.readText() })
    }
}

@Composable
internal actual fun rememberTextFileSaver(onResult: (Result<Unit>) -> Unit): (fileName: String, text: String) -> Unit = { name, text ->
    DesktopDialogs.saveFile(name, "Save backup") { file ->
        if (file != null) onResult(runCatching { file.writeText(text) })
    }
}
