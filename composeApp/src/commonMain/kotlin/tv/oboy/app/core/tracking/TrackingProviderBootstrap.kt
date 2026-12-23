package tv.oboy.app.core.tracking

import tv.oboy.app.features.simkl.SimklAuthRepository
import tv.oboy.app.features.simkl.SimklMutationRepository
import tv.oboy.app.features.simkl.SimklLibraryRepository
import tv.oboy.app.features.simkl.SimklProgressRepository
import tv.oboy.app.features.simkl.SimklRatings
import tv.oboy.app.features.simkl.SimklTrackingLibraryProvider
import tv.oboy.app.features.simkl.SimklTrackingProgressProvider
import tv.oboy.app.features.simkl.SimklWatchedSyncAdapter
import tv.oboy.app.features.simkl.SimklSyncRepository
import tv.oboy.app.features.tracking.TrackingProviderRegistry
import tv.oboy.app.features.mdblist.MdbListTracker
import tv.oboy.app.features.trakt.TraktAuthRepository
import tv.oboy.app.features.trakt.TraktLibraryRepository
import tv.oboy.app.features.trakt.TraktRatings
import tv.oboy.app.features.trakt.TraktScrobbleRepository
import tv.oboy.app.features.trakt.TraktSyncRepository
import tv.oboy.app.features.trakt.TraktTrackingLibraryProvider
import tv.oboy.app.features.trakt.TraktTrackingProgressProvider
import tv.oboy.app.features.watching.sync.TraktWatchedSyncAdapter

fun ensureTrackingProvidersRegistered() {
    MdbListTracker.register()
    TraktAuthRepository.descriptor
    TraktScrobbleRepository.ensureRegistered()
    TraktSyncRepository.state
    TraktLibraryRepository.uiState
    SimklAuthRepository.descriptor
    SimklSyncRepository.state
    SimklLibraryRepository.uiState
    SimklProgressRepository.uiState
    SimklMutationRepository.ensureRegistered()
    TrackingProviderRegistry.registerLibraryProvider(TraktTrackingLibraryProvider)
    TrackingProviderRegistry.registerLibraryProvider(SimklTrackingLibraryProvider)
    TrackingProviderRegistry.registerWatchedProvider(TraktWatchedSyncAdapter)
    TrackingProviderRegistry.registerWatchedProvider(SimklWatchedSyncAdapter)
    TrackingProviderRegistry.registerProgressProvider(TraktTrackingProgressProvider)
    TrackingProviderRegistry.registerProgressProvider(SimklTrackingProgressProvider)
    TrackingProviderRegistry.registerRatingProvider(TraktRatings)
    TrackingProviderRegistry.registerRatingProvider(SimklRatings)
}
