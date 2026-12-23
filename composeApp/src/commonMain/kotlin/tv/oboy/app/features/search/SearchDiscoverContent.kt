package tv.oboy.app.features.search

import tv.oboy.app.core.ui.oboyHorizontalScroll

import androidx.compose.ui.draw.clip

import androidx.compose.foundation.layout.aspectRatio

import androidx.compose.foundation.clickable

import androidx.compose.foundation.background

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import tv.oboy.app.core.ui.OboyLoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tv.oboy.app.core.network.NetworkCondition
import tv.oboy.app.core.ui.OboyDropdownChip
import tv.oboy.app.core.ui.OboyDropdownOption
import tv.oboy.app.core.ui.OboyNetworkOfflineCard
import tv.oboy.app.features.home.MetaPreview
import tv.oboy.app.features.home.components.PosterGridRow
import tv.oboy.app.features.home.components.PosterGridSkeletonRow
import tv.oboy.app.features.home.components.HomeEmptyStateCard
import oboy.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource

internal fun LazyListScope.discoverContent(
    state: DiscoverUiState,
    isSourceLoading: Boolean,
    columns: Int,
    networkCondition: NetworkCondition,
    onTypeSelected: (String) -> Unit,
    onCatalogSelected: (String) -> Unit,
    onGenreSelected: (String?) -> Unit,
    onRetry: (() -> Unit)? = null,
    watchedKeys: Set<String> = emptySet(),
    fullyWatchedSeriesKeys: Set<String> = emptySet(),
    onPosterClick: ((MetaPreview) -> Unit)? = null,
    onPosterLongClick: ((MetaPreview) -> Unit)? = null,
    channels: DiscoverChannels? = null,
) {
    item {
        DiscoverSectionHeader(modifier = Modifier.padding(horizontal = 16.dp))
    }
    item {
        DiscoverFilterRow(
            state = state,
            modifier = Modifier.padding(horizontal = 16.dp),
            onTypeSelected = onTypeSelected,
            onCatalogSelected = onCatalogSelected,
            onGenreSelected = onGenreSelected,
            channels = channels,
        )
    }
    if (channels != null && channels.active) {
        discoverChannelGrid(channels, columns)
        return
    }
    state.selectedCatalog?.let { selectedCatalog ->
        item {
            Text(
                text = stringResource(
                    Res.string.discover_catalog_context,
                    selectedCatalog.addonName,
                    selectedCatalog.type.displayTypeLabel(),
                ),
                modifier = Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    when {
        (state.isLoading || isSourceLoading) && state.items.isEmpty() -> {
            items(2) {
                PosterGridSkeletonRow(
                    columns = columns,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }

        state.items.isEmpty() -> {
            item {
                DiscoverEmptyStateCard(
                    reason = state.emptyStateReason,
                    errorMessage = state.errorMessage,
                    networkCondition = networkCondition,
                    onRetry = onRetry,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }

        else -> {
            items(count = (state.items.size + columns - 1) / columns) { rowIndex ->
                val firstIndex = rowIndex * columns
                PosterGridRow(
                    items = state.items.subList(firstIndex, minOf(firstIndex + columns, state.items.size)),
                    columns = columns,
                    modifier = Modifier.padding(horizontal = 16.dp),
                    watchedKeys = watchedKeys,
                    fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
                    onPosterClick = onPosterClick,
                    onPosterLongClick = onPosterLongClick,
                )
            }
            if (state.isLoading) {
                item {
                    CatalogLoadingFooter(
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DiscoverSectionHeader(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(Res.string.compose_search_discover_title),
        modifier = modifier,
        style = MaterialTheme.typography.displaySmall,
        color = MaterialTheme.colorScheme.onBackground,
    )
}

@Composable
private fun DiscoverFilterRow(
    state: DiscoverUiState,
    onTypeSelected: (String) -> Unit,
    onCatalogSelected: (String) -> Unit,
    onGenreSelected: (String?) -> Unit,
    modifier: Modifier = Modifier,
    channels: DiscoverChannels? = null,
) {
    Row(
        modifier = modifier.oboyHorizontalScroll(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val channelMode = channels?.active == true
        val typeOptions = buildList {
            if (state.typeOptions.isNotEmpty()) add(OboyDropdownOption(key = DISCOVER_TYPE_ALL, label = "All"))
            state.typeOptions.forEach { add(OboyDropdownOption(key = it, label = it.displayTypeLabel())) }
            if (channels != null) add(OboyDropdownOption(key = DISCOVER_TYPE_CHANNELS, label = "Channels"))
        }
        OboyDropdownChip(
            title = stringResource(Res.string.discover_select_type),
            label = when {
                channelMode -> "Channels"
                state.selectedType == DISCOVER_TYPE_ALL -> "All"
                else -> state.selectedType?.displayTypeLabel() ?: stringResource(Res.string.discover_type)
            },
            selectedKey = if (channelMode) DISCOVER_TYPE_CHANNELS else state.selectedType,
            options = typeOptions,
            enabled = typeOptions.isNotEmpty(),
            onSelected = {
                if (it.key == DISCOVER_TYPE_CHANNELS) {
                    channels?.onActive?.invoke(true)
                } else {
                    channels?.onActive?.invoke(false)
                    onTypeSelected(it.key)
                }
            },
        )
        if (channelMode && channels != null) {
            OboyDropdownChip(
                title = "Choose a category",
                label = channels.selectedCategory ?: "All channels",
                selectedKey = channels.selectedCategory ?: "",
                options = listOf(OboyDropdownOption(key = "", label = "All channels")) +
                    channels.categories.map { (name, count) -> OboyDropdownOption(key = name, label = "$name ($count)") },
                enabled = channels.categories.isNotEmpty(),
                onSelected = { channels.onCategory(it.key.ifBlank { null }) },
            )
            return@Row
        }
        val showTypeInCatalog = state.selectedType == DISCOVER_TYPE_ALL
        OboyDropdownChip(
            title = stringResource(Res.string.discover_select_catalog),
            label = state.selectedCatalog?.catalogName ?: stringResource(Res.string.discover_catalog),
            selectedKey = state.selectedCatalogKey,
            options = state.catalogOptions.map { option ->
                OboyDropdownOption(
                    key = option.key,
                    label = if (showTypeInCatalog) "${option.catalogName} · ${option.type.displayTypeLabel()}" else option.catalogName,
                )
            },
            enabled = state.catalogOptions.isNotEmpty(),
            onSelected = { onCatalogSelected(it.key) },
        )

        val selectedCatalog = state.selectedCatalog
        val genreOptions = buildList {
            if (selectedCatalog?.genreRequired != true) {
                add(OboyDropdownOption(key = "", label = stringResource(Res.string.discover_all_genres)))
            }
            addAll(state.genreOptions.map { genre -> OboyDropdownOption(key = genre, label = genre) })
        }
        OboyDropdownChip(
            title = stringResource(Res.string.discover_select_genre),
            label = state.selectedGenre ?: stringResource(Res.string.discover_all_genres),
            selectedKey = state.selectedGenre ?: "",
            options = genreOptions,
            enabled = genreOptions.size > 1 || selectedCatalog?.genreRequired == true,
            onSelected = { option ->
                onGenreSelected(option.key.ifBlank { null })
            },
        )
    }
}

@Composable
private fun CatalogLoadingFooter(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        OboyLoadingIndicator(
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun DiscoverEmptyStateCard(
    reason: DiscoverEmptyStateReason?,
    errorMessage: String?,
    networkCondition: NetworkCondition,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (
        reason == DiscoverEmptyStateReason.RequestFailed &&
        (networkCondition == NetworkCondition.NoInternet || networkCondition == NetworkCondition.ServersUnreachable)
    ) {
        OboyNetworkOfflineCard(
            condition = networkCondition,
            modifier = modifier,
            onRetry = onRetry,
        )
        return
    }

    val title: String
    val message: String

    when (reason) {
        DiscoverEmptyStateReason.NoActiveAddons -> {
            title = stringResource(Res.string.home_empty_no_sources_title)
            message = stringResource(Res.string.search_empty_no_sources_message)
        }

        DiscoverEmptyStateReason.NoDiscoverCatalogs -> {
            title = stringResource(Res.string.discover_empty_no_catalogs_title)
            message = stringResource(Res.string.discover_empty_no_catalogs_message)
        }

        DiscoverEmptyStateReason.RequestFailed -> {
            title = stringResource(Res.string.discover_empty_load_failed_title)
            message = errorMessage ?: stringResource(Res.string.discover_empty_load_failed_message)
        }

        DiscoverEmptyStateReason.NoResults, null -> {
            title = stringResource(Res.string.discover_empty_no_results_title)
            message = stringResource(Res.string.discover_empty_no_results_message)
        }
    }

    HomeEmptyStateCard(
        modifier = modifier,
        title = title,
        message = message,
        actionLabel = if (reason == DiscoverEmptyStateReason.RequestFailed) {
            stringResource(Res.string.action_retry)
        } else {
            null
        },
        onActionClick = if (reason == DiscoverEmptyStateReason.RequestFailed) onRetry else null,
    )
}

@Composable
private fun String.displayTypeLabel(): String =
    when (lowercase()) {
        "movie" -> stringResource(Res.string.media_movies)
        "series" -> stringResource(Res.string.media_series)
        "anime" -> stringResource(Res.string.media_anime)
        "channel" -> stringResource(Res.string.media_channels)
        "tv" -> stringResource(Res.string.media_tv)
        else -> replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
    }

internal const val DISCOVER_TYPE_CHANNELS = "\u0000channels"

/** Live channels shown in Discover when the type is Channels. */
internal class DiscoverChannels(
    val active: Boolean,
    val categories: List<Pair<String, Int>>,
    val selectedCategory: String?,
    val channels: List<tv.oboy.app.features.iptv.LiveChannel>,
    val onActive: (Boolean) -> Unit,
    val onCategory: (String?) -> Unit,
)

private fun LazyListScope.discoverChannelGrid(channels: DiscoverChannels, columns: Int) {
    val list = channels.channels
    if (list.isEmpty()) {
        item(key = "discover-channels-empty") {
            HomeEmptyStateCard(
                modifier = Modifier.padding(horizontal = 16.dp),
                title = "No channels",
                message = "Add an IPTV playlist, Xtream login or MAC portal in Settings to browse its channels here.",
            )
        }
        return
    }
    val perRow = (columns + 1).coerceAtLeast(3)
    items(count = (list.size + perRow - 1) / perRow, key = { "discover-ch-row-$it" }) { rowIndex ->
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            for (i in 0 until perRow) {
                val ch = list.getOrNull(rowIndex * perRow + i)
                Box(Modifier.weight(1f)) { if (ch != null) DiscoverChannelTile(ch) }
            }
        }
    }
}

@Composable
private fun DiscoverChannelTile(ch: tv.oboy.app.features.iptv.LiveChannel) {
    androidx.compose.foundation.layout.Column(
        Modifier.fillMaxWidth()
            .androidxClip()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .clickable { tv.oboy.app.features.iptv.LiveTvPlayback.play(ch) }
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 10f),
            contentAlignment = Alignment.Center,
        ) {
            if (ch.logo != null) {
                coil3.compose.AsyncImage(ch.logo, ch.name, contentScale = androidx.compose.ui.layout.ContentScale.Fit, modifier = Modifier.padding(4.dp))
            } else {
                Text(ch.name.take(3).uppercase(), style = MaterialTheme.typography.titleSmall)
            }
        }
        Text(ch.name, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
    }
}

private fun Modifier.androidxClip(): Modifier = this.then(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)))
