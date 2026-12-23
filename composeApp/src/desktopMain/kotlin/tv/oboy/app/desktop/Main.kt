package tv.oboy.app.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import tv.oboy.app.App
import tv.oboy.app.core.sync.AppForegroundMonitor
import tv.oboy.app.core.sync.AppVisibility

/** Sets up every store before the first screen reads it, as the Android app does at start. */
private fun initializeStorage() {
    tv.oboy.app.core.auth.AuthStorage.initialize(DesktopContext)
    tv.oboy.app.core.poster.CustomPosterUrlStorage.initialize(DesktopContext)
    tv.oboy.app.core.storage.PlatformLocalAccountDataCleaner.initialize(DesktopContext)
    tv.oboy.app.core.sync.SyncClientIdentityStorage.initialize(DesktopContext)
    tv.oboy.app.core.ui.CardDepthStyleStorage.initialize(DesktopContext)
    tv.oboy.app.core.ui.PosterCardStyleStorage.initialize(DesktopContext)
    tv.oboy.app.features.addons.AddonHttpClientProvider.initialize(DesktopContext)
    tv.oboy.app.features.addons.AddonStorage.initialize(DesktopContext)
    tv.oboy.app.features.calendar.CalendarStorage.initialize(DesktopContext)
    tv.oboy.app.features.collection.CollectionMobileSettingsStorage.initialize(DesktopContext)
    tv.oboy.app.features.collection.CollectionStorage.initialize(DesktopContext)
    tv.oboy.app.features.debrid.DebridSettingsStorage.initialize(DesktopContext)
    tv.oboy.app.features.details.MetaScreenSettingsStorage.initialize(DesktopContext)
    tv.oboy.app.features.details.SeasonViewModeStorage.initialize(DesktopContext)
    tv.oboy.app.features.downloads.DownloadsStorage.initialize(DesktopContext)
    tv.oboy.app.features.home.HomeCatalogSettingsStorage.initialize(DesktopContext)
    tv.oboy.app.features.library.LibraryDisplaySettingsStorage.initialize(DesktopContext)
    tv.oboy.app.features.library.LibraryStorage.initialize(DesktopContext)
    tv.oboy.app.features.mdblist.MdbListSettingsStorage.initialize(DesktopContext)
    tv.oboy.app.features.mdblist.PlatformMdbListAuthPersistence.initialize(DesktopContext)
    tv.oboy.app.features.mdblist.PlatformMdbListSyncStorage.initialize(DesktopContext)
    tv.oboy.app.features.membership.MemberAssetStorage.initialize(DesktopContext)
    tv.oboy.app.features.notifications.EpisodeReleaseNotificationsStorage.initialize(DesktopContext)
    tv.oboy.app.features.p2p.P2pSettingsStorage.initialize(DesktopContext)
    tv.oboy.app.features.player.PlayerSettingsStorage.initialize(DesktopContext)
    tv.oboy.app.features.player.PlayerTrackPreferenceStorage.initialize(DesktopContext)
    tv.oboy.app.features.profiles.AvatarStorage.initialize(DesktopContext)
    tv.oboy.app.features.profiles.ProfilePinCacheStorage.initialize(DesktopContext)
    tv.oboy.app.features.profiles.ProfileStorage.initialize(DesktopContext)
    tv.oboy.app.features.search.DiscoverSelectionStorage.initialize(DesktopContext)
    tv.oboy.app.features.search.SearchHistoryStorage.initialize(DesktopContext)
    tv.oboy.app.features.servers.ServerStorage.initialize(DesktopContext)
    tv.oboy.app.features.settings.SentrySettingsStorage.initialize(DesktopContext)
    tv.oboy.app.features.settings.ThemeSettingsStorage.initialize(DesktopContext)
    tv.oboy.app.features.shuffle.EpisodeShuffleStorage.initialize(DesktopContext)
    tv.oboy.app.features.simkl.SimklAuthStorage.initialize(DesktopContext)
    tv.oboy.app.features.simkl.SimklSyncStorage.initialize(DesktopContext)
    tv.oboy.app.features.streams.BingeGroupCacheStorage.initialize(DesktopContext)
    tv.oboy.app.features.streams.StreamBadgeSettingsStorage.initialize(DesktopContext)
    tv.oboy.app.features.streams.StreamLinkCacheStorage.initialize(DesktopContext)
    tv.oboy.app.features.tmdb.TmdbSettingsStorage.initialize(DesktopContext)
    tv.oboy.app.features.trakt.TraktAuthStorage.initialize(DesktopContext)
    tv.oboy.app.features.trakt.TraktCommentsStorage.initialize(DesktopContext)
    tv.oboy.app.features.trakt.TraktLibraryStorage.initialize(DesktopContext)
    tv.oboy.app.features.trakt.TraktSettingsStorage.initialize(DesktopContext)
    tv.oboy.app.features.trakt.TraktSyncStorage.initialize(DesktopContext)
    tv.oboy.app.features.watched.WatchedStorage.initialize(DesktopContext)
    tv.oboy.app.features.watchprogress.ContinueWatchingEnrichmentStorage.initialize(DesktopContext)
    tv.oboy.app.features.watchprogress.ContinueWatchingPreferencesStorage.initialize(DesktopContext)
    tv.oboy.app.features.watchprogress.ResumePromptStorage.initialize(DesktopContext)
    tv.oboy.app.features.watchprogress.WatchProgressStorage.initialize(DesktopContext)}

fun main() {
    System.setProperty("skiko.renderApi", System.getProperty("skiko.renderApi") ?: "")
    initializeStorage()
    application {
        val state = rememberWindowState(width = 1280.dp, height = 800.dp)
        val fullscreen by DesktopWindowState.fullscreen.collectAsState()
        LaunchedEffect(fullscreen) {
            state.placement = if (fullscreen) WindowPlacement.Fullscreen else WindowPlacement.Floating
        }
        Window(
            onCloseRequest = ::exitApplication,
            state = state,
            title = "Oboy TV",
            onKeyEvent = { e ->
                if (e.type != KeyEventType.KeyDown) return@Window false
                when (e.key) {
                    Key.F11 -> { DesktopWindowState.fullscreen.value = !DesktopWindowState.fullscreen.value; true }
                    Key.Escape -> if (DesktopWindowState.fullscreen.value) { DesktopWindowState.fullscreen.value = false; true } else false
                    else -> false
                }
            },
        ) {
            LaunchedEffect(window) {
                window.addWindowFocusListener(object : java.awt.event.WindowFocusListener {
                    override fun windowGainedFocus(e: java.awt.event.WindowEvent?) { AppForegroundMonitor.visibility.value = AppVisibility.Foreground }
                    override fun windowLostFocus(e: java.awt.event.WindowEvent?) {}
                })
            }
            App()
        }
    }
}
