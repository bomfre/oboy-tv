package tv.oboy.app.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import tv.oboy.app.core.ui.controls.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import tv.oboy.app.core.ui.OboyToastController
import tv.oboy.app.features.iptv.LiveGuide
import tv.oboy.app.features.iptv.LiveTvRepository
import tv.oboy.app.features.iptv.OboyBackup
import tv.oboy.app.features.iptv.rememberTextFileImporter
import tv.oboy.app.features.iptv.rememberTextFileSaver
import tv.oboy.app.features.servers.ServerStorage

internal fun LazyListScope.backupSettingsContent() {
    item(key = "backup_page") { BackupPage() }
}

@Composable
private fun BackupPage() {
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<String?>(null) }
    val saver = rememberTextFileSaver { result ->
        status = result.fold({ "Backup saved." }, { it.message ?: "Couldn't save the backup." })
    }
    val picker = rememberTextFileImporter { picked ->
        picked.onFailure { status = it.message ?: "Couldn't read the file." }
        picked.onSuccess { text ->
            status = "Restoring…"
            scope.launch {
                status = runCatching { OboyBackup.restore(text) }.fold(
                    onSuccess = { r ->
                        buildString {
                            append("Restored ${r.sources} source${if (r.sources == 1) "" else "s"}")
                            if (r.addons > 0) append(", ${r.addons} addon${if (r.addons == 1) "" else "s"}")
                            if (r.titles > 0) append(", ${r.titles} saved title${if (r.titles == 1) "" else "s"}")
                            append(".")
                            if (r.failedSources.isNotEmpty()) append(" Couldn't sign in to: ${r.failedSources.joinToString()}.")
                        }
                    },
                    onFailure = { it.message ?: "Restore failed." },
                )
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Heading("BACKUP")
        ActionCard(
            title = "Back up data",
            body = "Saves one file with your sources and their logins, addons, collections, My list, Watch later, " +
                "live favourites and folders, and your choices. Keep it private: it holds your logins.",
            action = "Export",
        ) { saver(OboyBackup.fileName(), OboyBackup.export()) }
        ActionCard(
            title = "Restore data",
            body = "Sets this device up from an Oboy TV backup file, then loads its sources. A Freboy TV backup works too.",
            action = "Import",
        ) { picker() }
        status?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
        }
        ActionCard(
            title = "Run setup again",
            body = "Opens the first-start setup: profile, Home look, languages, folders and a new source.",
            action = "Open",
        ) { tv.oboy.app.features.setup.SetupWizard.open() }
        Heading("FOLDERS")
        FoldersSection()
        Heading("RECORDINGS")
        RecordingsSection()
        Heading("STORAGE")
        ActionCard("Clear guide data", "Deletes the saved TV guide. It loads again when you open a channel.", "Clear") {
            scope.launch { LiveGuide.clear(); OboyToastController.show("Guide data cleared.") }
        }
        ActionCard("Refresh cached lists", "Loads every playlist and its channels again now.", "Refresh") {
            LiveTvRepository.refresh(force = true)
            OboyToastController.show("Reloading your playlists…")
        }
        ActionCard(
            "Reset Live TV and search choices",
            "Layout, Home style and sports choices go back to their defaults. Sources, favourites and folders stay.",
            "Reset",
        ) {
            listOf("iptv.live.layout", "search.layout", "sports.settings", "home.style").forEach { ServerStorage.write(it, null) }
            tv.oboy.app.features.sports.SportsRepository.reload()
            OboyToastController.show("Choices reset. Restart the app to see every default.")
        }
        Spacer(Modifier.padding(bottom = 24.dp))
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp))
}

@Composable
private fun ActionCard(title: String, body: String, action: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        FilledTonalButton(onClick = onClick) { Text(action) }
    }
}
