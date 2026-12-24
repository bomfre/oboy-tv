package tv.oboy.app.core.platform

import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import android.content.ActivityNotFoundException
import android.content.Context
import android.os.Environment
import android.os.storage.StorageManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import tv.oboy.app.core.tv.DeviceMode
import tv.oboy.app.core.ui.controls.Button
import tv.oboy.app.core.ui.controls.Dialog
import tv.oboy.app.core.ui.controls.OutlinedButton
import tv.oboy.app.core.ui.controls.TextButton
import tv.oboy.app.core.ui.oboySheetColor
import java.io.File

/** What someone is choosing in the app's own file browser. */
internal sealed class Browse(val title: String) {
    class Folder(title: String) : Browse(title)
    class OneFile(title: String, val extensions: Set<String>, val needsAllFiles: Boolean = true) : Browse(title)
}

/**
 * Oboy TV's own folder and file browser. Android TV has no system one (it only says "You don't have an
 * app that can do this"), so TVs always use this; phones use it when the system picker is missing.
 */
@Composable
internal fun rememberFileBrowser(browse: Browse, onPicked: (File) -> Unit): () -> Unit {
    var open by remember { mutableStateOf(false) }
    val picked by rememberUpdatedState(onPicked)
    if (open) FileBrowserDialog(browse, onDismiss = { open = false }) { open = false; picked(it) }
    val askStorage = rememberStorageAccessRequest { open = true }
    val askPictures = rememberPictureAccessRequest { open = true }
    return { if (browse is Browse.OneFile && !browse.needsAllFiles) askPictures() else askStorage() }
}

/** Runs the system picker, or [browser] on a TV and on devices that don't have one. */
internal fun systemPickerOr(browser: () -> Unit, launch: () -> Unit) {
    if (DeviceMode.isTv) {
        browser()
        return
    }
    try {
        launch()
    } catch (_: ActivityNotFoundException) {
        browser()
    }
}

internal class StoragePlace(val label: String, val detail: String, val folder: File)

/** This device's storage and any USB drive or card, then the app's own folders, which need no permission. */
@Suppress("DEPRECATION")
internal fun storagePlaces(context: Context): List<StoragePlace> {
    val manager = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
    val own = context.externalMediaDirs.orEmpty().filterNotNull()
    val roots = (listOf(Environment.getExternalStorageDirectory()) +
        (own + context.getExternalFilesDirs(null).orEmpty().filterNotNull()).map { File(it.path.substringBefore("/Android/")) } +
        (if (android.os.Build.VERSION.SDK_INT >= 30) manager?.storageVolumes.orEmpty().mapNotNull { it.directory } else emptyList()))
        .distinctBy { it.path }
        .filter { it.isDirectory }
    fun name(folder: File): String {
        if (folder.path == Environment.getExternalStorageDirectory().path) return if (DeviceMode.isTv) "This TV" else "This device"
        return runCatching { manager?.getStorageVolume(folder)?.getDescription(context) }.getOrNull() ?: "USB drive or card"
    }
    return roots.map { StoragePlace(name(it), it.path, it) } +
        own.map { StoragePlace("Oboy TV's folder on ${name(File(it.path.substringBefore("/Android/")))}", "Always works, no permission needed", it) }
}

private class Listing(val folders: List<File>, val files: List<File>, val readable: Boolean)

private fun list(folder: File, browse: Browse): Listing {
    val entries = folder.listFiles() ?: return Listing(emptyList(), emptyList(), readable = false)
    val visible = entries.filterNot { it.name.startsWith(".") }
    return Listing(
        folders = visible.filter { it.isDirectory }.sortedBy { it.name.lowercase() },
        files = if (browse is Browse.OneFile) {
            visible.filter { it.isFile && it.extension.lowercase() in browse.extensions }.sortedByDescending { it.lastModified() }
        } else emptyList(),
        readable = true,
    )
}

/** Files of the wanted kind in the places people usually put them, so there is little to browse. */
private fun usualFiles(places: List<StoragePlace>, browse: Browse): List<File> {
    if (browse !is Browse.OneFile) return emptyList()
    return places.flatMap { place -> listOf(place.folder) + listOf("Download", "Documents", "Pictures", "Oboy TV").map { File(place.folder, it) } }
        .flatMap { list(it, browse).files }
        .distinctBy { it.path }
        .sortedByDescending { it.lastModified() }
        .take(8)
}

/** Android can call a folder writable and still refuse, so try it. */
internal fun canSaveIn(folder: File): Boolean = runCatching {
    folder.mkdirs()
    val probe = File(folder, ".oboy-write-test")
    probe.writeBytes(byteArrayOf(1))
    probe.delete()
}.getOrDefault(false)

@Composable
private fun FileBrowserDialog(browse: Browse, onDismiss: () -> Unit, onPicked: (File) -> Unit) {
    val context = LocalContext.current
    var folder by remember { mutableStateOf<File?>(null) }
    var hasAccess by remember { mutableStateOf(OboyFiles.hasAllFilesAccess()) }
    var askedAgain by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val ask = rememberStorageAccessRequest { hasAccess = it; askedAgain = !it }
    val places = remember(hasAccess) { storagePlaces(context) }
    val usual by produceState(emptyList<File>(), hasAccess) { value = withContext(Dispatchers.IO) { usualFiles(places, browse) } }
    fun open(next: File?) { folder = next; problem = null }
    fun up() {
        val current = folder ?: return onDismiss()
        open(if (places.any { it.folder.path == current.path }) null else current.parentFile)
    }
    fun use(chosen: File) {
        if (canSaveIn(chosen)) onPicked(chosen)
        else problem = if (hasAccess) "Oboy TV can't save in this folder. Pick another one."
        else "Android doesn't let Oboy TV save here yet. Allow storage access, or pick one of Oboy TV's own folders."
    }

    Dialog(onDismissRequest = ::up, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BackHandler { up() }
        Surface(
            Modifier.widthIn(max = 720.dp).fillMaxWidth(0.9f).fillMaxHeight(0.9f),
            shape = RoundedCornerShape(24.dp), color = oboySheetColor(), contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(browse.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                val here = folder
                Text(
                    here?.path ?: "Pick where to look",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.StartEllipsis,
                )
                problem?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
                if (here != null && browse is Browse.Folder) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = { use(here) }) { Text("Use this folder") }
                        if (here.name != "Oboy TV") {
                            OutlinedButton(onClick = { use(File(here, "Oboy TV")) }) { Text("Use a new \"Oboy TV\" folder here") }
                        }
                    }
                }
                val listing by produceState<Listing?>(null, here, hasAccess) {
                    value = null
                    if (here != null) value = withContext(Dispatchers.IO) { list(here, browse) }
                }
                // Each time a folder opens, the highlight goes back to its list.
                val listFocus = remember { FocusRequester() }
                if (DeviceMode.isTv) {
                    LaunchedEffect(here, listing != null, hasAccess) {
                        repeat(3) { withFrameNanos { } }
                        runCatching { listFocus.requestFocus(FocusDirection.Down) }
                    }
                }
                LazyColumn(Modifier.weight(1f).focusRequester(listFocus).focusGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!hasAccess && (browse is Browse.Folder || (browse as Browse.OneFile).needsAllFiles)) {
                        item(key = "allow") {
                            Entry(
                                Icons.Rounded.Lock, "Allow storage access",
                                if (askedAgain) "Still off. Press OK, find Oboy TV in the list, press OK to allow it, then press Back."
                                else "Needed for folders outside Oboy TV's own.",
                            ) { ask() }
                        }
                    }
                    if (here == null) {
                        if (usual.isNotEmpty()) {
                            items(usual, key = { "usual:${it.path}" }) { f -> Entry(Icons.Rounded.Description, f.name, f.parent.orEmpty()) { onPicked(f) } }
                        }
                        items(places, key = { "place:${it.folder.path}" }) { p -> Entry(Icons.Rounded.Storage, p.label, p.detail) { open(p.folder) } }
                    } else {
                        item(key = "up:${here.path}") { Entry(Icons.Rounded.ArrowUpward, "Up one folder", null) { up() } }
                        listing?.let { l ->
                            items(l.folders, key = { it.path }) { f -> Entry(Icons.Rounded.Folder, f.name, null) { open(f) } }
                            items(l.files, key = { it.path }) { f -> Entry(Icons.Rounded.Description, f.name, null) { onPicked(f) } }
                            if (l.folders.isEmpty() && l.files.isEmpty()) {
                                item(key = "empty") {
                                    Text(
                                        when {
                                            !l.readable -> "This folder can't be opened."
                                            browse is Browse.OneFile -> "No matching files here."
                                            else -> "No folders inside this one."
                                        },
                                        Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("Cancel") }
            }
        }
    }
}

@Composable
private fun Entry(icon: ImageVector, title: String, detail: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.size(14.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!detail.isNullOrBlank()) {
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
