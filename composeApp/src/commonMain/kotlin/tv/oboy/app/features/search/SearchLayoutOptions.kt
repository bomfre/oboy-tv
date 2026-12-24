package tv.oboy.app.features.search

import tv.oboy.app.core.ui.oboyHorizontalScroll

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.ViewDay
import tv.oboy.app.core.ui.controls.FilterChip
import androidx.compose.material3.Icon
import tv.oboy.app.core.ui.controls.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import tv.oboy.app.features.home.HomeCatalogSection
import tv.oboy.app.features.home.MetaPreview
import tv.oboy.app.features.home.components.HomePosterCard
import tv.oboy.app.features.home.components.PosterGridRow
import tv.oboy.app.features.iptv.IptvSearch
import tv.oboy.app.features.iptv.LiveChannel
import tv.oboy.app.features.iptv.LiveTvPlayback
import tv.oboy.app.features.library.LibrarySeriesTypes
import tv.oboy.app.features.servers.ServerStorage
import kotlinx.coroutines.flow.MutableStateFlow

enum class SearchLayout(val label: String) { ROWS("Rows"), GRID("Grid"), LIST("List") }
enum class SearchTypeFilter(val label: String) { ALL("All"), MOVIES("Movies"), SERIES("Series"), LIVE("Channels") }

/** The search screen's layout and type filter, kept across visits. */
object SearchLayoutOptions {
    val layout = MutableStateFlow(
        ServerStorage.read("search.layout")?.let { v -> SearchLayout.entries.firstOrNull { it.name == v } } ?: SearchLayout.ROWS,
    )
    val filter = MutableStateFlow(SearchTypeFilter.ALL)

    fun setLayout(value: SearchLayout) {
        layout.value = value
        ServerStorage.write("search.layout", value.name)
    }
}

internal fun MetaPreview.matchesFilter(filter: SearchTypeFilter): Boolean = when (filter) {
    SearchTypeFilter.ALL -> true
    SearchTypeFilter.MOVIES -> type !in LibrarySeriesTypes && type != "channel"
    SearchTypeFilter.SERIES -> type in LibrarySeriesTypes
    SearchTypeFilter.LIVE -> false
}

/** Every result in one list, duplicates removed, best name matches first. */
internal fun mergedResults(sections: List<HomeCatalogSection>, query: String, filter: SearchTypeFilter): List<MetaPreview> {
    val seen = HashSet<String>()
    val all = sections.flatMap { it.items }.filter { it.matchesFilter(filter) && seen.add("${it.type}:${it.id}") }
    val ranked = IptvSearch.rank(all, query) { it.name }
    val rankedIds = ranked.map { it.id }.toHashSet()
    return ranked + all.filter { it.id !in rankedIds }
}

@Composable
internal fun SearchOptionsBar(
    layout: SearchLayout,
    filter: SearchTypeFilter,
    onLayout: (SearchLayout) -> Unit,
    onFilter: (SearchTypeFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).oboyHorizontalScroll(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SearchTypeFilter.entries.forEach { f ->
                FilterChip(selected = f == filter, onClick = { onFilter(f) }, label = { Text(f.label) })
            }
        }
        val next = SearchLayout.entries[(layout.ordinal + 1) % SearchLayout.entries.size]
        IconButton(onClick = { onLayout(next) }) {
            Icon(
                when (layout) {
                    SearchLayout.ROWS -> Icons.Rounded.ViewDay
                    SearchLayout.GRID -> Icons.Rounded.GridView
                    SearchLayout.LIST -> Icons.AutoMirrored.Rounded.ViewList
                },
                contentDescription = "Layout: ${layout.label}. Switch to ${next.label}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Live TV channels that match the search; tap to watch. */
internal fun LazyListScope.liveSearchRow(channels: List<LiveChannel>, horizontalPadding: androidx.compose.ui.unit.Dp) {
    if (channels.isEmpty()) return
    item(key = "search_live_tv") {
        Column(Modifier.padding(bottom = 12.dp)) {
            Text("Live TV", style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 6.dp))
            tv.oboy.app.core.ui.OboyLazyRow(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = horizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(channels, key = { i, c -> "$i|${c.id}" }) { _, ch ->
                    Column(
                        Modifier.width(120.dp).clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .clickable { LiveTvPlayback.play(ch) }
                            .padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (ch.logo != null) {
                                AsyncImage(ch.logo, ch.name, contentScale = ContentScale.Fit, modifier = Modifier.padding(6.dp))
                            } else {
                                Text(ch.name.take(3).uppercase(), style = MaterialTheme.typography.titleSmall)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(ch.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

/** Results as a vertical poster grid, or a list with title and details. */
internal fun LazyListScope.verticalSearchResults(
    results: List<MetaPreview>,
    layout: SearchLayout,
    columns: Int,
    horizontalPadding: androidx.compose.ui.unit.Dp,
    watchedKeys: Set<String>,
    fullyWatchedSeriesKeys: Set<String>,
    onPosterClick: ((MetaPreview) -> Unit)?,
    onPosterLongClick: ((MetaPreview) -> Unit)?,
) {
    if (layout == SearchLayout.GRID) {
        val rows = results.chunked(columns.coerceAtLeast(2))
        items(rows.size, key = { "search_grid_$it" }) { index ->
            PosterGridRow(
                items = rows[index],
                columns = columns.coerceAtLeast(2),
                modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 6.dp),
                watchedKeys = watchedKeys,
                fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
                onPosterClick = onPosterClick,
                onPosterLongClick = onPosterLongClick,
            )
        }
    } else {
        items(results, key = { "search_list_${it.type}_${it.id}" }) { item ->
            Row(
                Modifier.fillMaxWidth()
                    .clickable(enabled = onPosterClick != null) { onPosterClick?.invoke(item) }
                    .padding(horizontal = horizontalPadding, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(64.dp)) {
                    HomePosterCard(item = item, onClick = onPosterClick?.let { { it(item) } })
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val sub = listOfNotNull(
                        if (item.type in LibrarySeriesTypes) "Series" else "Movie",
                        item.releaseInfo?.takeIf { it.isNotBlank() },
                    ).joinToString(" · ")
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    item.description?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
