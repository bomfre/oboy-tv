package tv.oboy.app.features.watching.sync

import tv.oboy.app.features.profiles.ProfileRepository
import tv.oboy.app.features.tracking.TrackingProviderId
import tv.oboy.app.features.tracking.TrackingRefreshIntent
import tv.oboy.app.features.tracking.TrackingWatchedProvider
import tv.oboy.app.features.trakt.EpisodeMappingEntry
import tv.oboy.app.features.trakt.TraktHistoryService
import tv.oboy.app.features.trakt.TraktSnapshotProjection
import tv.oboy.app.features.trakt.TraktSyncRepository
import tv.oboy.app.features.trakt.TraktWatchedEpisodeMappings
import tv.oboy.app.features.watched.WatchedItem
import kotlin.concurrent.Volatile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

object TraktWatchedSyncAdapter : TrackingWatchedProvider {
    override val providerId: TrackingProviderId = TrackingProviderId.TRAKT

    override suspend fun pull(
        profileId: Int,
        pageSize: Int,
    ): List<WatchedItem> {
        if (profileId != ProfileRepository.activeProfileId) return emptyList()
        TraktSyncRepository.refresh(TrackingRefreshIntent.AUTOMATIC)
        val state = TraktSyncRepository.state.value
        if (!state.snapshot.isInitialized && state.errorMessage != null) error(state.errorMessage)
        return watched(TraktSyncRepository.projection.value, TraktWatchedEpisodeMappings.remapped.value).items
    }

    override suspend fun pullExtraWatchedKeys(profileId: Int): Set<String> =
        if (profileId == ProfileRepository.activeProfileId) {
            TraktSyncRepository.awaitLoaded()
            watched(TraktSyncRepository.projection.value, TraktWatchedEpisodeMappings.remapped.value).extraWatchedKeys
        } else {
            emptySet()
        }

    override fun observeExtraWatchedKeys(profileId: Int): Flow<Set<String>> =
        combine(TraktSyncRepository.projection, TraktWatchedEpisodeMappings.remapped) { projection, mappings ->
            if (profileId == ProfileRepository.activeProfileId) watched(projection, mappings).extraWatchedKeys else emptySet()
        }.distinctUntilChanged()

    @Volatile
    private var lastWatched: Triple<TraktSnapshotProjection, Map<String, Map<Pair<Int, Int>, EpisodeMappingEntry>>, TraktWatchedProjection>? = null

    private fun watched(
        projection: TraktSnapshotProjection,
        mappings: Map<String, Map<Pair<Int, Int>, EpisodeMappingEntry>>,
    ): TraktWatchedProjection {
        lastWatched?.let { (cachedProjection, cachedMappings, value) ->
            if (cachedProjection === projection && cachedMappings === mappings) return value
        }
        return projection.watchedInAddonNumbering(mappings).also { lastWatched = Triple(projection, mappings, it) }
    }

    override suspend fun push(
        profileId: Int,
        items: Collection<WatchedItem>,
    ) {
        if (items.isEmpty() || profileId != ProfileRepository.activeProfileId) return
        TraktHistoryService.addToHistory(items.filter(WatchedItem::shouldSyncToTraktHistory))
    }

    override suspend fun delete(
        profileId: Int,
        items: Collection<WatchedItem>,
    ) {
        if (items.isEmpty() || profileId != ProfileRepository.activeProfileId) return
        TraktHistoryService.removeFromHistory(items.filter(WatchedItem::shouldSyncToTraktHistory))
    }
}

internal fun WatchedItem.shouldSyncToTraktHistory(): Boolean {
    val normalizedType = type.trim().lowercase()
    return normalizedType == "movie" ||
        normalizedType == "film" ||
        (season != null && episode != null)
}
