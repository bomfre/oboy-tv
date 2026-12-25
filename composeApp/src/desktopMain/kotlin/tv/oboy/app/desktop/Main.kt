package tv.oboy.app.desktop

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import tv.oboy.app.desktop.input.GameControllers
import tv.oboy.app.features.player.PlayerKeyBridge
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
import tv.oboy.app.desktop.input.windowsTouchScroll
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

private val RemoteKeys = setOf(Key.DirectionLeft, Key.DirectionRight, Key.DirectionUp, Key.DirectionDown)

/** Moving the mouse takes over from the arrow keys: their highlight goes away until they are used again. */
private fun androidx.compose.ui.Modifier.hidesRemoteHighlight() = pointerInput(Unit) {
    fun mouse() = runCatching { java.awt.MouseInfo.getPointerInfo()?.location }.getOrNull()
    var last = mouse()
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            // Pages that open or scroll under a resting mouse also send moves, but the mouse itself stays put.
            val at = mouse()
            val from = last
            val moved = if (at == null || from == null) at != from else at.distance(from) > 2.0
            if (moved) last = at
            if (moved || event.type == androidx.compose.ui.input.pointer.PointerEventType.Press) {
                tv.oboy.app.core.tv.RemoteHighlight.mouseUsed()
            }
        }
    }
}

fun main() {
    System.setProperty("skiko.renderApi", System.getProperty("skiko.renderApi") ?: "")
    initializeStorage()
    PlayerKeyBridge.desktop = true
    tv.oboy.app.desktop.input.installWindowsTouchScroll()
    application {
        val state = rememberWindowState(placement = WindowPlacement.Maximized, width = 1280.dp, height = 800.dp)
        val fullscreen by DesktopWindowState.fullscreen.collectAsState()
        val pip by DesktopWindowState.pictureInPicture.collectAsState()
        var placementBeforeFullscreen by remember { mutableStateOf(WindowPlacement.Maximized) }
        LaunchedEffect(fullscreen) {
            if (fullscreen) {
                if (state.placement != WindowPlacement.Fullscreen) placementBeforeFullscreen = state.placement
                state.placement = WindowPlacement.Fullscreen
            } else if (state.placement == WindowPlacement.Fullscreen) {
                state.placement = placementBeforeFullscreen
            }
        }
        LaunchedEffect(Unit) {
            PlayerKeyBridge.toggleFullscreen = {
                DesktopWindowState.pictureInPicture.value = false
                DesktopWindowState.fullscreen.value = !DesktopWindowState.fullscreen.value
            }
            PlayerKeyBridge.togglePictureInPicture = {
                DesktopWindowState.fullscreen.value = false
                DesktopWindowState.pictureInPicture.value = !DesktopWindowState.pictureInPicture.value
            }
        }
        LaunchedEffect(Unit) { tv.oboy.app.core.ui.desktopExit = ::exitApplication }
        val playerOpen by DesktopWindowState.playerOpen.collectAsState()
        LaunchedEffect(playerOpen) { if (!playerOpen) DesktopWindowState.pictureInPicture.value = false }
        Window(
            onCloseRequest = ::exitApplication,
            state = state,
            title = "Oboy TV",
            alwaysOnTop = pip,
            onPreviewKeyEvent = { e ->
                if (e.type == KeyEventType.KeyDown) {
                    if (e.key in RemoteKeys) tv.oboy.app.core.tv.RemoteHighlight.keyUsed()
                    when (e.key) {
                        Key.F11 -> { PlayerKeyBridge.toggleFullscreen?.invoke(); return@Window true }
                        // B on a controller always goes back; full screen is how the TV interface is meant to look.
                        Key.Escape -> if (!GameControllers.sending) when {
                            DesktopWindowState.pictureInPicture.value -> { DesktopWindowState.pictureInPicture.value = false; return@Window true }
                            DesktopWindowState.fullscreen.value -> { DesktopWindowState.fullscreen.value = false; return@Window true }
                            else -> Unit
                        }
                        else -> Unit
                    }
                }
                PlayerKeyBridge.handler?.invoke(e) ?: false
            },
            onKeyEvent = { e ->
                // Escape works like a back button once nothing on screen has used it.
                if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) {
                    tv.oboy.app.core.ui.DesktopBackDispatcher.back()
                } else {
                    false
                }
            },
        ) {
            tv.oboy.app.desktop.input.ClickableHandCursor(window)
            LaunchedEffect(window) { GameControllers.run(window) }
            androidx.compose.runtime.DisposableEffect(window) {
                // The mouse's back button (button 4) goes back, like in a browser.
                val listener = java.awt.event.AWTEventListener { event ->
                    if (event is java.awt.event.MouseEvent && event.id == java.awt.event.MouseEvent.MOUSE_RELEASED && event.button == 4) {
                        tv.oboy.app.core.ui.DesktopBackDispatcher.back()
                    }
                }
                java.awt.Toolkit.getDefaultToolkit().addAWTEventListener(listener, java.awt.AWTEvent.MOUSE_EVENT_MASK)
                onDispose { java.awt.Toolkit.getDefaultToolkit().removeAWTEventListener(listener) }
            }
            LaunchedEffect(window) {
                window.minimumSize = java.awt.Dimension(360, 220)
                window.addWindowFocusListener(object : java.awt.event.WindowFocusListener {
                    override fun windowGainedFocus(e: java.awt.event.WindowEvent?) { AppForegroundMonitor.visibility.value = AppVisibility.Foreground }
                    override fun windowLostFocus(e: java.awt.event.WindowEvent?) {}
                })
            }
            PictureInPictureWindowEffect(state, pip)
            androidx.compose.foundation.layout.Box(
                androidx.compose.ui.Modifier.windowsTouchScroll().hidesRemoteHighlight(),
            ) {
                App()
            }
        }
    }
}
