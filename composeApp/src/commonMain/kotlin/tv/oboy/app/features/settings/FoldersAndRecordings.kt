package tv.oboy.app.features.settings

import tv.oboy.app.core.tv.DeviceMode
import tv.oboy.app.core.platform.rememberStorageAccessRequest
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import tv.oboy.app.core.ui.controls.FilledTonalButton
import androidx.compose.material3.Icon
import tv.oboy.app.core.ui.controls.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import tv.oboy.app.core.ui.controls.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import tv.oboy.app.core.platform.OboyFiles
import tv.oboy.app.core.platform.rememberFolderPicker
import tv.oboy.app.isIos
import tv.oboy.app.core.ui.OboyToastController
import tv.oboy.app.features.downloads.DownloadFolders
import tv.oboy.app.features.recordings.RecordingFile
import tv.oboy.app.features.recordings.RecordingStore
import tv.oboy.app.features.recordings.Recordings

/** Download and recording folders, chosen anywhere on the phone or SD card. */
@Composable
internal fun FoldersSection() {
    if (isIos) {
        // An iPhone app can only save in its own folder.
        Text(
            "Downloads and recordings are kept inside Oboy TV. You also find them in the Files app, under On My iPhone > Oboy TV.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
        return
    }
    var downloadId by remember { mutableStateOf(DownloadFolders.selectedId()) }
    var recordingPath by remember { mutableStateOf(RecordingStore.folderPath()) }
    var recordingCustom by remember { mutableStateOf(RecordingStore.customFolder()) }

    var hasAccess by remember { mutableStateOf(OboyFiles.hasAllFilesAccess()) }
    var afterAccess by remember { mutableStateOf<(() -> Unit)?>(null) }
    val askForAccess = rememberStorageAccessRequest { granted ->
        hasAccess = granted
        if (granted) afterAccess?.invoke()
        else if (afterAccess != null) OboyToastController.show("Without storage access Oboy TV can't save there.", 4000L)
        afterAccess = null
    }

    /** Uses the folder now, or once the person has allowed it. The TV's own browser has checked it already. */
    fun use(path: String?, save: (String) -> Unit) {
        when {
            path == null -> OboyToastController.show("That folder can't be used. Pick one on this device or a card.")
            DeviceMode.isTv || OboyFiles.hasAllFilesAccess() -> { hasAccess = OboyFiles.hasAllFilesAccess(); save(path) }
            else -> { afterAccess = { save(path) }; askForAccess() }
        }
    }

    val downloadPicker = rememberFolderPicker { picked ->
        use(picked) { path ->
            DownloadFolders.select("custom:$path")
            downloadId = DownloadFolders.selectedId()
            OboyToastController.show("New downloads go to $path")
        }
    }
    val recordingPicker = rememberFolderPicker { picked ->
        use(picked) { path ->
            RecordingStore.setCustomFolder(path)
            recordingCustom = path
            recordingPath = RecordingStore.folderPath()
            OboyToastController.show("Recordings go to $recordingPath")
        }
    }

    if (!hasAccess) StorageAccessCard(onAllow = askForAccess)
    val downloadLabel = DownloadFolders.options().firstOrNull { it.id == downloadId }
        ?.let { if (it.id.startsWith("custom:")) it.detail else it.label } ?: "Inside the app"
    FolderCard(
        title = "Download folder",
        value = downloadLabel,
        onPick = downloadPicker,
        onReset = if (downloadId != "private") { { DownloadFolders.select("private"); downloadId = "private" } } else null,
    )
    FolderCard(
        title = "Recording folder",
        value = recordingPath,
        onPick = recordingPicker,
        onReset = if (recordingCustom != null) {
            { RecordingStore.setCustomFolder(null); recordingCustom = null; recordingPath = RecordingStore.folderPath() }
        } else null,
    )
}

@Composable
private fun StorageAccessCard(onAllow: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)).padding(18.dp),
    ) {
        Text("Storage access", style = MaterialTheme.typography.titleMedium)
        Text(
            "Lets Oboy TV save downloads, recordings and backups in the folders you choose, and open a backup file.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FilledTonalButton(onClick = onAllow, modifier = Modifier.padding(top = 8.dp)) { Text("Allow") }
    }
}

@Composable
private fun FolderCard(title: String, value: String, onPick: () -> Unit, onReset: (() -> Unit)?) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)).padding(18.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            FilledTonalButton(onClick = onPick) { Text("Choose folder") }
            if (onReset != null) TextButton(onClick = onReset) { Text("Use default") }
        }
    }
}

/** Recordings made from live TV, newest first. */
@Composable
internal fun RecordingsSection() {
    var files by remember { mutableStateOf<List<RecordingFile>>(emptyList()) }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(tick) { files = runCatching { RecordingStore.list() }.getOrDefault(emptyList()) }
    if (files.isEmpty()) {
        Text(
            "No recordings yet. While a live channel plays, use the record button at the top of the player.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
        )
        return
    }
    for (f in files) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)).padding(start = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                Text(f.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(sizeText(f.sizeBytes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { Recordings.play(f) }) { Icon(Icons.Default.PlayArrow, "Play") }
            IconButton(onClick = {
                if (Recordings.active.value?.path?.let { f.path.endsWith(it) } == true) {
                    OboyToastController.show("This recording is still running.")
                } else if (RecordingStore.delete(f.path)) tick++
            }) { Icon(Icons.Default.Delete, "Delete") }
        }
    }
}

private fun sizeText(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "${(bytes * 10 / (1L shl 30)) / 10.0} GB"
    bytes >= 1L shl 20 -> "${bytes / (1L shl 20)} MB"
    else -> "${bytes / 1024} KB"
}
