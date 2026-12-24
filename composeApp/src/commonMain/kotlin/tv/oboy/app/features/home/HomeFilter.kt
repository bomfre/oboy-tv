package tv.oboy.app.features.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Tv
import tv.oboy.app.core.ui.controls.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import tv.oboy.app.features.catalog.CatalogTarget
import tv.oboy.app.features.servers.ServerRepository
import tv.oboy.app.features.servers.ServerStorage

/**
 * What Home shows, picked at its top left as in Freboy TV: everything, one kind (Movies, Series,
 * Music) from all addons and playlists, or one playlist / account. Rows keep the order set in
 * Settings > Layout > Home catalogs.
 */
sealed interface HomeFilter {
    val label: String
    data object All : HomeFilter { override val label = "Everything" }
    data object Movies : HomeFilter { override val label = "Movies" }
    data object Series : HomeFilter { override val label = "Series" }
    data object Music : HomeFilter { override val label = "Music" }
    data class Source(val connectionId: String, val name: String) : HomeFilter { override val label = name }
}

object HomeFilterSettings {
    private const val KEY = "home.filter"
    private val _filter = MutableStateFlow<HomeFilter>(HomeFilter.All)
    val filter: StateFlow<HomeFilter> = _filter.asStateFlow()
    private var loaded = false

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        _filter.value = when (val saved = ServerStorage.read(KEY)) {
            "movies" -> HomeFilter.Movies
            "series" -> HomeFilter.Series
            "music" -> HomeFilter.Music
            null, "", "all" -> HomeFilter.All
            else -> saved.removePrefix("source:").let { id ->
                val name = ServerRepository.uiState.value.connections.firstOrNull { it.id == id }?.name ?: "Playlist"
                HomeFilter.Source(id, name)
            }
        }
    }

    fun set(filter: HomeFilter) {
        _filter.value = filter
        ServerStorage.write(
            KEY,
            when (filter) {
                HomeFilter.All -> "all"
                HomeFilter.Movies -> "movies"
                HomeFilter.Series -> "series"
                HomeFilter.Music -> "music"
                is HomeFilter.Source -> "source:" + filter.connectionId
            },
        )
    }
}

private fun String.isMusicType() = lowercase().let { it == "music" || it == "audio" || it == "radio" || it == "podcast" }

/** Whether a Home row belongs to the chosen view. */
internal fun HomeFilter.accepts(section: HomeCatalogSection): Boolean {
    val type = section.target.contentType.lowercase()
    return when (this) {
        HomeFilter.All -> true
        HomeFilter.Movies -> type == "movie" || type == "film"
        HomeFilter.Series -> type == "series" || type == "tv" || type == "show"
        HomeFilter.Music -> type.isMusicType() || section.title.contains("music", ignoreCase = true)
        is HomeFilter.Source -> (section.target as? CatalogTarget.Server)?.connectionId == connectionId
    }
}

/** The picker at the top left of Home. */
@Composable
internal fun HomeFilterPicker(modifier: Modifier = Modifier) {
    HomeFilterSettings.ensureLoaded()
    val filter by HomeFilterSettings.filter.collectAsState()
    val servers by ServerRepository.uiState.collectAsState()
    var open by remember { mutableStateOf(false) }
    val icon = when (filter) {
        HomeFilter.All -> Icons.Rounded.Dashboard
        HomeFilter.Movies -> Icons.Rounded.Movie
        HomeFilter.Series -> Icons.Rounded.Tv
        HomeFilter.Music -> Icons.Rounded.LibraryMusic
        is HomeFilter.Source -> Icons.Rounded.LiveTv
    }
    Box(modifier) {
        Row(
            Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.10f))
                .clickable { open = true }.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                filter.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 2.dp),
            )
            Icon(Icons.Rounded.ArrowDropDown, "Choose what Home shows")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            listOf(HomeFilter.All, HomeFilter.Movies, HomeFilter.Series, HomeFilter.Music).forEach { f ->
                DropdownMenuItem(text = { Text(f.label) }, onClick = { HomeFilterSettings.set(f); open = false })
            }
            val sources = servers.enabledConnections
            if (sources.isNotEmpty()) {
                HorizontalDivider()
                sources.forEach { c ->
                    DropdownMenuItem(
                        text = { Text(c.name) },
                        leadingIcon = { Icon(Icons.Rounded.LiveTv, null) },
                        onClick = { HomeFilterSettings.set(HomeFilter.Source(c.id, c.name)); open = false },
                    )
                }
            }
        }
    }
}
