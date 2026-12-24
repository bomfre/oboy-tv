package tv.oboy.app.features.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.items
import tv.oboy.app.core.ui.controls.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import tv.oboy.app.core.ui.OboyLazyRow
import tv.oboy.app.core.ui.SourcePriorityList
import tv.oboy.app.core.ui.SourcePriorityRow
import tv.oboy.app.features.addons.AddonRepository
import tv.oboy.app.features.addons.ManagedAddon
import tv.oboy.app.features.addons.enabledAddons

private fun ManagedAddon.canSearch(): Boolean =
    manifest?.catalogs?.any { c -> c.extra.any { it.name == "search" } } == true

private fun ManagedAddon.hasMeta(): Boolean =
    manifest?.resources?.any { it.name == "meta" } == true

/** "All" and one chip per search addon, under the search box. Picking one searches only that addon. */
@Composable
internal fun SearchSourceChips(addons: List<ManagedAddon>, onChange: () -> Unit, modifier: Modifier = Modifier) {
    val picked by SearchSources.only.collectAsState()
    val prefs by SearchSources.prefs.collectAsState()
    val searchable = remember(addons, prefs) {
        SearchSources.ordered(addons.enabledAddons().filter { it.canSearch() }, prefs.searchOrder)
    }
    if (searchable.size < 2) return
    OboyLazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) {
        item(key = "all") {
            FilterChip(selected = picked == null, onClick = { SearchSources.pick(null); onChange() }, label = { Text("All") })
        }
        items(searchable, key = { it.manifestUrl }) { addon ->
            FilterChip(
                selected = picked == addon.manifestUrl,
                onClick = { SearchSources.pick(addon.manifestUrl); onChange() },
                label = { Text(addon.displayTitle, maxLines = 1) },
            )
        }
    }
}

/** Settings > Content & Discovery: search order, details order and addon (playback) priority. */
@Composable
internal fun SearchSourceSettings(modifier: Modifier = Modifier) {
    val addonsState by AddonRepository.uiState.collectAsState()
    val prefs by SearchSources.prefs.collectAsState()
    val installed = addonsState.addons.filter { it.manifest != null }
    val searchable = SearchSources.ordered(installed.filter { it.canSearch() }, prefs.searchOrder)
    val metas = SearchSources.ordered(installed.filter { it.hasMeta() }, prefs.metaOrder)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Heading("Search order", "The first addon's results are shown first. Switch one off to leave it out of \"All\"; you can still pick it under the search box.")
        SourcePriorityList(
            rows = searchable.map { SourcePriorityRow(it.manifestUrl, it.displayTitle, enabled = it.manifestUrl !in prefs.searchOff) },
            onMove = { key, d -> SearchSources.moveSearch(searchable.map { it.manifestUrl }, key, d) },
            onToggle = SearchSources::setInAll,
            emptyText = "No installed addon can search.",
        )
        Heading("Details order", "Which addon is asked first for a film's or series' details, artwork and episodes. The next one is used when it has nothing.")
        SourcePriorityList(
            rows = metas.map { SourcePriorityRow(it.manifestUrl, it.displayTitle) },
            onMove = { key, d -> SearchSources.moveMeta(metas.map { it.manifestUrl }, key, d) },
            emptyText = "No installed addon gives details.",
        )
        Heading("Addon priority", "The order of addons everywhere else, and of the sources you see when you press Play. The first one is tried first by auto-play.")
        val all = addonsState.addons
        SourcePriorityList(
            rows = all.map { SourcePriorityRow(it.manifestUrl, it.displayTitle, subtitle = if (it.enabled) null else "Turned off") },
            onMove = { key, d ->
                val from = all.indexOfFirst { it.manifestUrl == key }
                if (from >= 0) AddonRepository.moveAddon(from, (from + d).coerceIn(0, all.lastIndex))
            },
        )
    }
}

@Composable
private fun Heading(title: String, text: String) {
    Column {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
