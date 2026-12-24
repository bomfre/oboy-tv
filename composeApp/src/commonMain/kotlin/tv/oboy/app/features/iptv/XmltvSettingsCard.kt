package tv.oboy.app.features.iptv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import tv.oboy.app.core.ui.controls.IconButton
import androidx.compose.material3.MaterialTheme
import tv.oboy.app.core.ui.controls.OutlinedButton
import tv.oboy.app.core.ui.controls.OutlinedTextField
import tv.oboy.app.core.ui.controls.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.dp

/** Settings for XMLTV guide links: add or remove links, a time offset, and the playlists' own guides. */
@Composable
fun XmltvSettingsCard(modifier: Modifier = Modifier) {
    val settings by XmltvGuide.settings.collectAsState()
    val status by XmltvGuide.status.collectAsState()
    var link by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Add guide links for channels without a guide, such as M3U playlists. Plain and .gz XMLTV files both work.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        settings.urls.forEach { url ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(url, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                IconButton(onClick = { XmltvGuide.update { it.copy(urls = it.urls - url) } }) { Icon(Icons.Filled.Close, "Remove") }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = link,
                onValueChange = { link = it },
                label = { Text("Guide link") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                enabled = link.isNotBlank(),
                onClick = {
                    val url = link.trim().let { if ("://" in it) it else "http://$it" }
                    XmltvGuide.update { it.copy(urls = (it.urls + url).distinct()) }
                    link = ""
                },
            ) { Text("Add") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Time offset", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Move every programme by whole hours if the guide is in the wrong time zone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = { XmltvGuide.update { it.copy(offsetHours = (it.offsetHours - 1).coerceAtLeast(-12)) } }) { Text("−") }
            Text((if (settings.offsetHours > 0) "+" else "") + "${settings.offsetHours} h")
            IconButton(onClick = { XmltvGuide.update { it.copy(offsetHours = (it.offsetHours + 1).coerceAtMost(14)) } }) { Text("+") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Use playlists' own guides", style = MaterialTheme.typography.bodyLarge)
                Text("The guide links M3U playlists name in their header.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = settings.usePlaylistGuides, onCheckedChange = { on -> XmltvGuide.update { it.copy(usePlaylistGuides = on) } })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = {
                XmltvGuide.invalidate()
                scope.launch { LiveGuide.clear() }
                TvGuide.show()
            }) { Text("Reload and open the TV guide") }
        }
        status?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
