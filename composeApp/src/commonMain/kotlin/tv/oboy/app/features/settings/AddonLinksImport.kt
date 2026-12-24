package tv.oboy.app.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import tv.oboy.app.core.ui.controls.Button
import androidx.compose.material3.MaterialTheme
import tv.oboy.app.core.ui.controls.OutlinedTextField
import androidx.compose.material3.Text
import tv.oboy.app.core.ui.controls.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import tv.oboy.app.features.addons.AddAddonResult
import tv.oboy.app.features.addons.AddonRepository
import tv.oboy.app.features.iptv.rememberTextFileImporter

/** Pulls every addon link (manifest.json address) out of pasted text or a file, e.g. a list copied from Nuvio. */
internal fun addonLinksIn(text: String): List<String> =
    Regex("""(?:https?|stremio)://[^\s"'<>,\]\[]+""").findAll(text)
        .map { it.value.trimEnd('.', ')', ';').replaceFirst(Regex("^stremio://"), "https://") }
        .filter { it.contains("manifest.json") || it.endsWith("/") || !it.substringAfterLast('/').contains('.') }
        .distinct()
        .toList()

internal fun LazyListScope.addonLinksImportItem() {
    item(key = "addon_links_import") { AddonLinksImportCard() }
}

@Composable
private fun AddonLinksImportCard() {
    var open by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun importAll(source: String) {
        val links = addonLinksIn(source)
        if (links.isEmpty()) { status = "No addon links found."; return }
        busy = true
        status = "Adding ${links.size} addons…"
        scope.launch {
            var added = 0
            val failed = mutableListOf<String>()
            for (link in links) {
                when (val r = runCatching { AddonRepository.addAddon(link) }.getOrElse { AddAddonResult.Error(it.message ?: "failed") }) {
                    is AddAddonResult.Success -> added++
                    is AddAddonResult.TrackingConsentRequired -> {
                        runCatching { AddonRepository.installWithTrackingConsent(r.manifest) }
                        added++
                    }
                    is AddAddonResult.Error -> failed += link.take(60)
                }
            }
            status = buildString {
                append("Added $added of ${links.size} addons.")
                if (failed.isNotEmpty()) append(" Couldn't add: " + failed.joinToString())
            }
            busy = false
        }
    }

    val picker = rememberTextFileImporter { picked ->
        picked.onSuccess { importAll(it) }.onFailure { status = it.message ?: "Couldn't read the file." }
    }

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Import addons from Nuvio or a list", style = MaterialTheme.typography.titleMedium)
        Text(
            "Paste addon links (one or many, from Nuvio, Stremio or anywhere) or pick a text or JSON file that has them. " +
                "Every manifest link found is added. Collections exported from Nuvio go in Settings > Collections > Import.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (open) {
            OutlinedTextField(text, { text = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                label = { Text("Addon links") })
            Button(enabled = !busy && text.isNotBlank(), onClick = { importAll(text) }) { Text("Add these addons") }
        } else {
            TextButton(onClick = { open = true }) { Text("Paste links") }
        }
        TextButton(enabled = !busy, onClick = { picker() }) { Text("Choose a file") }
        status?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}
