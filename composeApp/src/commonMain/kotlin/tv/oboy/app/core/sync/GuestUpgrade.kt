package tv.oboy.app.core.sync

import tv.oboy.app.core.build.AppFeaturePolicy
import tv.oboy.app.features.addons.AddonRepository
import tv.oboy.app.features.collection.CollectionSyncService
import tv.oboy.app.features.home.HomeCatalogSettingsSyncService
import tv.oboy.app.features.library.LibraryRepository
import tv.oboy.app.features.plugins.PluginRepository
import tv.oboy.app.features.profiles.ProfileRepository
import tv.oboy.app.features.watched.WatchedRepository
import tv.oboy.app.features.watchprogress.WatchProgressRepository

/**
 * Copies everything a guest has on this device into the account they are signing in to.
 *
 * It runs with the account's session open but the app still in guest mode, so no sync can replace local data
 * halfway through. Nothing here removes or overwrites what the account holds, and every step can be repeated:
 * if one fails, the person stays a guest with all their data and can try again.
 */
internal object GuestUpgrade {
    suspend fun copyIntoAccount(userId: String) {
        val original = ProfileRepository.activeProfileId
        val profiles = ProfileRepository.state.value.profiles.map { it.profileIndex }
        try {
            for (profileId in profiles.sortedByDescending { it == original }) {
                if (ProfileRepository.activeProfileId != profileId) ProfileRepository.selectProfile(profileId)
                copyProfile(profileId)
            }
        } finally {
            if (ProfileRepository.activeProfileId != original) ProfileRepository.selectProfile(original)
        }
        AppStateSync.sync()
        ProfileRepository.joinAccount(userId)
    }

    private suspend fun copyProfile(profileId: Int) {
        MediaServerSync.copyIntoAccount(profileId)
        AddonRepository.copyIntoAccount(profileId)
        if (AppFeaturePolicy.pluginsEnabled) PluginRepository.copyIntoAccount(profileId)
        ProfileSettingsSync.copyIntoAccount(profileId)
        ProviderCredentialSync.copyIntoAccount(profileId)
        LibraryRepository.copyIntoAccount(profileId)
        WatchProgressRepository.copyIntoAccount(profileId)
        WatchedRepository.copyIntoAccount(profileId)
        CollectionSyncService.copyIntoAccount(profileId)
        HomeCatalogSettingsSyncService.copyIntoAccount(profileId)
    }
}
