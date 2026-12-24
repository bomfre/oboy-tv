package tv.oboy.app.features.addons

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Refresh
import tv.oboy.app.core.ui.controls.FilterChip
import androidx.compose.material3.Icon
import tv.oboy.app.core.ui.controls.IconButton
import androidx.compose.material3.MaterialTheme
import tv.oboy.app.core.ui.controls.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import tv.oboy.app.core.ui.OboySurfaceCard
import tv.oboy.app.core.ui.OboyToastController
import tv.oboy.app.core.ui.oboy
import tv.oboy.app.core.ui.oboyHorizontalScroll
import tv.oboy.app.features.music.MusicAddon
import tv.oboy.app.features.music.MusicAddons
import tv.oboy.app.features.music.MusicArtwork

/** The installed music addons, below the film addons on the same page. */
internal fun LazyListScope.musicAddonsItem() {
    item(key = "music-addons") {
        val addons by MusicAddons.addons.collectAsStateWithLifecycle()
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Music addons", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.oboy.colors.textPrimary)
            Text(
                if (addons.isEmpty()) "Paste a music addon's link in the box above. Addons made for Eclipse Music or BitChord work, except ones locked to those apps."
                else "The addon at the top is asked for a song first. Use the arrows to change the order.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.oboy.colors.textMuted,
            )
            addons.forEachIndexed { index, addon -> MusicAddonCard(addon, first = index == 0, last = index == addons.lastIndex) }
        }
    }
}

@Composable
private fun MusicAddonCard(addon: MusicAddon, first: Boolean, last: Boolean) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    OboySurfaceCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MusicArtwork(addon.icon, 44.dp)
            Column(Modifier.weight(1f)) {
                Text(addon.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                // Only the host: the rest of the link can hold a private key.
                val host = addon.url.substringAfter("://").substringBefore('/').substringBefore('?')
                Text(
                    listOf(addon.version.takeIf { it.isNotEmpty() }?.let { "v$it" }, host).filterNotNull().joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.oboy.colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Switch(checked = addon.enabled, onCheckedChange = { MusicAddons.setEnabled(addon.url, it) })
        }
        if (addon.description.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(addon.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.oboy.colors.textMuted, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (addon.qualityOptions.isNotEmpty()) {
            Row(Modifier.oboyHorizontalScroll(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Quality", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.oboy.colors.textMuted)
                FilterChip(addon.pickedQuality == null, { MusicAddons.setQuality(addon.url, null) }, label = { Text("Automatic") })
                addon.qualityOptions.forEach { option ->
                    FilterChip(addon.pickedQuality == option.value, { MusicAddons.setQuality(addon.url, option.value) }, label = { Text(option.label) })
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            IconButton(onClick = { MusicAddons.move(addon.url, -1) }, enabled = !first) { Icon(Icons.Rounded.KeyboardArrowUp, "Move ${addon.name} up") }
            IconButton(onClick = { MusicAddons.move(addon.url, 1) }, enabled = !last) { Icon(Icons.Rounded.KeyboardArrowDown, "Move ${addon.name} down") }
            IconButton(
                enabled = !refreshing,
                onClick = {
                    refreshing = true
                    scope.launch {
                        val result = MusicAddons.refresh(addon.url)
                        refreshing = false
                        OboyToastController.show(result.fold({ "${it.name} works" }, { it.message ?: "${addon.name} didn't answer" }))
                    }
                },
            ) { Icon(Icons.Rounded.Refresh, "Check ${addon.name}", Modifier.size(24.dp)) }
            IconButton(onClick = { MusicAddons.remove(addon.url) }) { Icon(Icons.Rounded.Delete, "Remove ${addon.name}") }
        }
    }
}
