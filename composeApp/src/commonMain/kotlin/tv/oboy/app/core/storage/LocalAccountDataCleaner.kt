package tv.oboy.app.core.storage

import tv.oboy.app.core.build.AppFeaturePolicy
import tv.oboy.app.core.sync.SyncManager
import tv.oboy.app.core.sync.ProfileSettingsSync
import tv.oboy.app.core.sync.reloadAppState
import tv.oboy.app.core.tracking.ensureTrackingProvidersRegistered
import tv.oboy.app.features.addons.AddonRepository
import tv.oboy.app.features.catalog.CatalogRepository
import tv.oboy.app.features.collection.CollectionMobileSettingsRepository
import tv.oboy.app.features.collection.CollectionRepository
import tv.oboy.app.features.details.MetaDetailsRepository
import tv.oboy.app.features.details.MetaScreenSettingsRepository
import tv.oboy.app.features.home.HomeCatalogSettingsRepository
import tv.oboy.app.features.home.HomeRepository
import tv.oboy.app.features.calendar.CalendarRepository
import tv.oboy.app.features.library.LibraryRepository
import tv.oboy.app.features.membership.MemberAccessRepository
import tv.oboy.app.features.library.LibraryDisplaySettingsRepository
import tv.oboy.app.features.notifications.EpisodeReleaseNotificationsRepository
import tv.oboy.app.features.player.PlayerLaunchStore
import tv.oboy.app.features.player.PlayerSettingsRepository
import tv.oboy.app.features.p2p.P2pSettingsRepository
import tv.oboy.app.features.plugins.PluginRepository
import tv.oboy.app.features.player.SubtitleRepository
import tv.oboy.app.features.profiles.ProfileRepository
import tv.oboy.app.features.profiles.MAX_PROFILES
import tv.oboy.app.features.search.SearchRepository
import tv.oboy.app.features.servers.ServerRepository
import tv.oboy.app.features.settings.ThemeSettingsRepository
import tv.oboy.app.features.streams.StreamContextStore
import tv.oboy.app.features.streams.StreamBadgeSettingsRepository
import tv.oboy.app.features.streams.StreamLaunchStore
import tv.oboy.app.features.streams.StreamsRepository
import tv.oboy.app.features.tracking.TrackingProviderRegistry
import tv.oboy.app.features.tracking.TrackingSettingsRepository
import tv.oboy.app.core.ui.CardDepthStyleRepository
import tv.oboy.app.core.ui.PosterCardStyleRepository
import tv.oboy.app.features.usenet.UsenetRepository
import tv.oboy.app.features.watchprogress.ContinueWatchingPreferencesRepository
import tv.oboy.app.features.watchprogress.ContinueWatchingEnrichmentCache
import tv.oboy.app.features.watchprogress.WatchProgressRepository
import tv.oboy.app.features.watchprogress.WatchProgressSourceCoordinator
import tv.oboy.app.features.watched.WatchedRepository

internal object LocalAccountDataCleaner {
    fun wipe() {
        ensureTrackingProvidersRegistered()
        TrackingProviderRegistry.removeStoredProfiles(1..MAX_PROFILES)
        SyncManager.cancelAccountSync()
        WatchProgressSourceCoordinator.clearLocalState()
        ProfileSettingsSync.clearAccountState()
        ContinueWatchingEnrichmentCache.clearLocalState()
        WatchProgressRepository.clearLocalState()
        WatchedRepository.clearLocalState()
        LibraryRepository.runAccountStorageWipe {
            wipePlatformStorage()
        }

        ProfileRepository.clearInMemory()
        MemberAccessRepository.clearLocalState()
        AddonRepository.clearLocalState()
        ServerRepository.clearLocalState()
        if (AppFeaturePolicy.pluginsEnabled) {
            PluginRepository.clearLocalState()
        }
        HomeRepository.clear()
        HomeCatalogSettingsRepository.clearLocalState()
        MetaScreenSettingsRepository.clearLocalState()
        tv.oboy.app.features.shuffle.EpisodeShuffleRepository.clearLocalState()
        LibraryRepository.clearLocalState()
        LibraryDisplaySettingsRepository.clearLocalState()
        ContinueWatchingPreferencesRepository.clearLocalState()
        EpisodeReleaseNotificationsRepository.clearLocalState()
        CalendarRepository.clearLocalState()
        CollectionMobileSettingsRepository.clearLocalState()
        CollectionRepository.clearLocalState()
        ThemeSettingsRepository.clearLocalState()
        PosterCardStyleRepository.clearLocalState()
        CardDepthStyleRepository.clearLocalState()
        TrackingProviderRegistry.clearLocalState()
        TrackingSettingsRepository.clearLocalState()
        PlayerSettingsRepository.clearLocalState()
        StreamBadgeSettingsRepository.clearLocalState()
        P2pSettingsRepository.clearLocalState()
        UsenetRepository.clearLocalState()
        CatalogRepository.clear()
        StreamsRepository.clear()
        MetaDetailsRepository.clear()
        SearchRepository.reset()
        SubtitleRepository.clear()
        PlayerLaunchStore.clear()
        StreamLaunchStore.clear()
        StreamContextStore.clear()
        // Storage is empty now, so this drops the choices still in memory before someone else signs in.
        reloadAppState()
    }

    internal fun wipePlatformStorage(wipeStorage: () -> Unit = PlatformLocalAccountDataCleaner::wipe) {
        try {
            wipeStorage()
        } finally {
            ContinueWatchingEnrichmentCache.clearLocalState()
        }
    }
}

internal expect object PlatformLocalAccountDataCleaner {
    fun wipe()
}
