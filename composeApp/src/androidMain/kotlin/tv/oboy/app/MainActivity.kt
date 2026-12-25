package tv.oboy.app

import android.content.Intent
import android.content.res.Configuration
import tv.oboy.app.features.audiosync.AudioSyncFallback
import tv.oboy.app.features.autosync.AutoSyncPreferencesAndroid
import android.os.Bundle
import androidx.activity.compose.setContent

import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import tv.oboy.app.core.auth.AuthStorage
import tv.oboy.app.core.network.ServerConfigurationStorage
import tv.oboy.app.core.diagnostics.SentryInitializer
import tv.oboy.app.core.deeplink.handleAppUrl
import tv.oboy.app.core.storage.PlatformLocalAccountDataCleaner
import tv.oboy.app.core.sync.SyncClientIdentityStorage
import tv.oboy.app.features.addons.AddonHttpClientProvider
import tv.oboy.app.features.addons.AddonStorage
import tv.oboy.app.features.collection.CollectionMobileSettingsStorage
import tv.oboy.app.features.collection.CollectionStorage
import tv.oboy.app.features.debrid.DebridSettingsStorage
import tv.oboy.app.features.downloads.DownloadsLiveStatusPlatform
import tv.oboy.app.features.downloads.DownloadsPlatformDownloader
import tv.oboy.app.features.downloads.DownloadsStorage
import tv.oboy.app.features.library.LibraryDisplaySettingsStorage
import tv.oboy.app.features.membership.MemberAssetStorage
import tv.oboy.app.features.calendar.CalendarStorage
import tv.oboy.app.features.library.LibraryStorage
import tv.oboy.app.features.details.MetaScreenSettingsStorage
import tv.oboy.app.features.home.HomeCatalogSettingsStorage
import tv.oboy.app.features.mdblist.MdbListSettingsStorage
import tv.oboy.app.features.notifications.EpisodeReleaseNotificationPlatform
import tv.oboy.app.features.notifications.EpisodeReleaseNotificationsStorage
import tv.oboy.app.features.player.PlayerSettingsStorage
import tv.oboy.app.features.player.PlayerTrackPreferenceStorage
import tv.oboy.app.features.player.ExternalPlayerPlatform
import tv.oboy.app.features.player.SubtitleFileCache
import tv.oboy.app.features.player.PlayerPictureInPictureManager
import tv.oboy.app.features.player.PipRemoteActionReceiver
import tv.oboy.app.features.p2p.P2pSettingsStorage
import tv.oboy.app.features.p2p.P2pStreamingEngine
import tv.oboy.app.features.plugins.PluginStorage
import tv.oboy.app.features.profiles.AvatarStorage
import tv.oboy.app.features.profiles.ProfilePinCacheStorage
import tv.oboy.app.features.profiles.ProfileStorage
import tv.oboy.app.features.details.SeasonViewModeStorage
import tv.oboy.app.features.search.DiscoverSelectionStorage
import tv.oboy.app.features.search.SearchHistoryStorage
import tv.oboy.app.features.settings.SentrySettingsStorage
import tv.oboy.app.features.settings.AppIconOption
import tv.oboy.app.features.settings.AppIconPlatform
import tv.oboy.app.features.settings.ThemeSettingsStorage
import tv.oboy.app.features.trakt.TraktAuthStorage
import tv.oboy.app.features.trakt.TraktCommentsStorage
import tv.oboy.app.features.trakt.TraktLibraryStorage
import tv.oboy.app.features.trakt.TraktSyncStorage
import tv.oboy.app.features.trakt.TraktSettingsStorage
import tv.oboy.app.features.mdblist.PlatformMdbListAuthPersistence
import tv.oboy.app.features.mdblist.PlatformMdbListSyncStorage
import tv.oboy.app.features.servers.ServerStorage
import tv.oboy.app.features.simkl.SimklAuthStorage
import tv.oboy.app.features.simkl.SimklSyncStorage
import tv.oboy.app.features.tmdb.TmdbSettingsStorage
import tv.oboy.app.features.updater.AndroidAppUpdaterPlatform
import tv.oboy.app.core.ui.CardDepthStyleStorage
import tv.oboy.app.core.ui.PosterCardStyleStorage
import tv.oboy.app.core.poster.CustomPosterUrlStorage
import tv.oboy.app.features.usenet.UsenetPlatform
import tv.oboy.app.features.watched.WatchedStorage
import tv.oboy.app.features.streams.StreamLinkCacheStorage
import tv.oboy.app.features.streams.StreamBadgeSettingsStorage
import tv.oboy.app.features.streams.BingeGroupCacheStorage
import tv.oboy.app.features.watchprogress.ContinueWatchingEnrichmentStorage
import tv.oboy.app.features.watchprogress.ContinueWatchingPreferencesStorage
import tv.oboy.app.features.watchprogress.ResumePromptStorage
import tv.oboy.app.features.watchprogress.WatchProgressStorage

open class MainActivity : AppCompatActivity() {
    private var pipRemoteActionReceiver: PipRemoteActionReceiver? = null

    private fun applyEdgeToEdge() {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(scrim = android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(
                scrim = 0xFF020404.toInt(),
            ),
        )
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (tv.oboy.app.core.tv.DeviceMode.isTv) {
            val handler = tv.oboy.app.features.player.PlayerKeyBridge.handler
            if (handler != null && !tv.oboy.app.features.player.PlayerKeyBridge.textInputOpen &&
                handler(androidx.compose.ui.input.key.KeyEvent(event))
            ) {
                return true
            }
            // Compose uses Back to move the highlight to whatever surrounds it, for example from a player
            // button to the video, and then the app never hears about it. So Back goes straight to the app.
            if (event.keyCode == android.view.KeyEvent.KEYCODE_BACK) {
                return event.dispatch(this, window.decorView.keyDispatcherState, this)
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        applyEdgeToEdge()
        tv.oboy.app.core.tv.DeviceMode.isTv = runCatching {
            val ui = getSystemService(android.content.Context.UI_MODE_SERVICE) as android.app.UiModeManager
            ui.currentModeType == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION ||
                packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)
        }.getOrDefault(false)
        ThemeSettingsStorage.initialize(applicationContext)
        AppIconPlatform.initialize(applicationContext)
        SentrySettingsStorage.initialize(applicationContext)
        SentryInitializer.start(application)
        super.onCreate(savedInstanceState)
        AutoSyncPreferencesAndroid.initialize(applicationContext) // AutoSync hook
        AudioSyncFallback.initialize(applicationContext)
        window.setBackgroundDrawableResource(R.color.oboy_background)
        pipRemoteActionReceiver = PipRemoteActionReceiver.register(this)
        SyncClientIdentityStorage.initialize(applicationContext)
        AddonHttpClientProvider.initialize(applicationContext)
        AddonStorage.initialize(applicationContext)
        AuthStorage.initialize(applicationContext)
        ServerConfigurationStorage.initialize(applicationContext)
        tv.oboy.app.core.platform.OboyFiles.initialize(applicationContext)
        LibraryStorage.initialize(applicationContext)
        WatchedStorage.initialize(applicationContext)
        MetaScreenSettingsStorage.initialize(applicationContext)
        tv.oboy.app.features.shuffle.EpisodeShuffleStorage.initialize(applicationContext)
        HomeCatalogSettingsStorage.initialize(applicationContext)
        PlayerSettingsStorage.initialize(applicationContext)
        PlayerTrackPreferenceStorage.initialize(applicationContext)
        P2pSettingsStorage.initialize(applicationContext)
        P2pStreamingEngine.initialize(applicationContext)
        UsenetPlatform.initialize(applicationContext)
        ExternalPlayerPlatform.initialize(applicationContext)
        SubtitleFileCache.initialize(applicationContext)
        ProfileStorage.initialize(applicationContext)
        AvatarStorage.initialize(applicationContext)
        ProfilePinCacheStorage.initialize(applicationContext)
        MemberAssetStorage.initialize(applicationContext)
        DiscoverSelectionStorage.initialize(applicationContext)
        SearchHistoryStorage.initialize(applicationContext)
        SeasonViewModeStorage.initialize(applicationContext)
        PosterCardStyleStorage.initialize(applicationContext)
        CustomPosterUrlStorage.initialize(applicationContext)
        CardDepthStyleStorage.initialize(applicationContext)
        DebridSettingsStorage.initialize(applicationContext)
        TmdbSettingsStorage.initialize(applicationContext)
        MdbListSettingsStorage.initialize(applicationContext)
        TraktAuthStorage.initialize(applicationContext)
        TraktCommentsStorage.initialize(applicationContext)
        TraktLibraryStorage.initialize(applicationContext)
        TraktSettingsStorage.initialize(applicationContext)
        TraktSyncStorage.initialize(applicationContext)
        PlatformMdbListAuthPersistence.initialize(applicationContext)
        ServerStorage.initialize(applicationContext)
        tv.oboy.app.features.music.AndroidMusicEngine.appContext = applicationContext
        PlatformMdbListSyncStorage.initialize(applicationContext)
        SimklAuthStorage.initialize(applicationContext)
        SimklSyncStorage.initialize(applicationContext)
        LibraryDisplaySettingsStorage.initialize(applicationContext)
        ContinueWatchingPreferencesStorage.initialize(applicationContext)
        ResumePromptStorage.initialize(applicationContext)
        ContinueWatchingEnrichmentStorage.initialize(applicationContext)
        EpisodeReleaseNotificationsStorage.initialize(applicationContext)
        CalendarStorage.initialize(applicationContext)
        WatchProgressStorage.initialize(applicationContext)
        StreamLinkCacheStorage.initialize(applicationContext)
        StreamBadgeSettingsStorage.initialize(applicationContext)
        BingeGroupCacheStorage.initialize(applicationContext)
        PluginStorage.initialize(applicationContext)
        CollectionMobileSettingsStorage.initialize(applicationContext)
        CollectionStorage.initialize(applicationContext)
        DownloadsStorage.initialize(applicationContext)
        DownloadsPlatformDownloader.initialize(applicationContext)
        DownloadsLiveStatusPlatform.initialize(applicationContext)
        AndroidAppUpdaterPlatform.initialize(applicationContext)
        PlatformLocalAccountDataCleaner.initialize(applicationContext)
        EpisodeReleaseNotificationPlatform.initialize(applicationContext)
        EpisodeReleaseNotificationPlatform.bindActivity(this)
        handleIncomingAppIntent(intent)

        var loadingAnimation = false
        val launchIcon = AppIconOption.fromPlatformName(intent?.component?.className?.substringAfterLast('.'))
        splashScreen.setKeepOnScreenCondition { loadingAnimation }
        splashScreen.setOnExitAnimationListener {
            it.remove()
            applyEdgeToEdge()
        }
        setContent {
            CompositionLocalProvider(
                LocalLaunchAnimationLoading provides { loadingAnimation = it },
                LocalLaunchIcon provides launchIcon,
            ) {
                App()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingAppIntent(intent)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        PlayerPictureInPictureManager.onUserLeaveHint(this)
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        PlayerPictureInPictureManager.onPictureInPictureModeChanged(this, isInPictureInPictureMode)
    }

    override fun onDestroy() {
        EpisodeReleaseNotificationPlatform.unbindActivity(this)
        val receiver = pipRemoteActionReceiver
        if (receiver != null) {
            runCatching { unregisterReceiver(receiver) }
            pipRemoteActionReceiver = null
        }
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray,
    ) {
        if (EpisodeReleaseNotificationPlatform.handlePermissionRequestResult(requestCode, grantResults)) {
            return
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    }

    private fun handleIncomingAppIntent(intent: Intent?) {
        val appUrl = (intent?.dataString ?: intent?.getStringExtra(LinkActivity.EXTRA_LINK))?.trim().orEmpty()
        if (appUrl.isBlank()) return
        handleAppUrl(appUrl)
    }
}
