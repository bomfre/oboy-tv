package tv.oboy.app

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import tv.oboy.app.features.simkl.SimklSyncRepository
import tv.oboy.app.features.simkl.SimklMutationRepository
import tv.oboy.app.features.simkl.activeRewatchSessionId
import tv.oboy.app.features.simkl.mediaReference
import tv.oboy.app.core.ui.LocalPosterClickAnchor
import tv.oboy.app.core.ui.LocalVerticalBarPadding
import tv.oboy.app.core.ui.PosterCardStyleRepository
import tv.oboy.app.core.ui.collectMappedAsState
import tv.oboy.app.features.usenet.UsenetRepository
import tv.oboy.app.navigation.PosterNavigationState
import tv.oboy.app.navigation.posterNavigationEntry
import tv.oboy.app.core.auth.AuthRepository
import tv.oboy.app.core.auth.AuthState
import tv.oboy.app.core.auth.DeviceSessionRegistration
import tv.oboy.app.core.build.AppFeaturePolicy
import tv.oboy.app.core.deeplink.AppDeepLink
import tv.oboy.app.core.deeplink.AppDeepLinkRepository
import tv.oboy.app.core.format.formatReleaseDateForDisplay
import tv.oboy.app.core.network.NetworkCondition
import tv.oboy.app.core.network.NetworkStatusRepository
import tv.oboy.app.core.poster.playbackBackground
import tv.oboy.app.core.sync.AppForegroundMonitor
import tv.oboy.app.core.sync.AppVisibility
import tv.oboy.app.core.sync.ProfileSettingsSync
import tv.oboy.app.core.sync.SyncManager
import tv.oboy.app.core.ui.DisintegrationRequestController
import tv.oboy.app.core.ui.NativeTabBridge
import tv.oboy.app.core.ui.OboyCardDepthSurface
import tv.oboy.app.core.ui.OboyContinueWatchingActionSheet
import tv.oboy.app.core.ui.OboyFloatingPrompt
import tv.oboy.app.core.ui.OboyPosterZoomActionOverlay
import tv.oboy.app.core.ui.OboyStatusModal
import tv.oboy.app.core.ui.OboyToastController
import tv.oboy.app.core.ui.OboyToastHost
import tv.oboy.app.core.ui.PosterZoomAnchor
import tv.oboy.app.core.ui.PosterZoomAnchorHolder
import tv.oboy.app.core.ui.PosterZoomOverlayAction
import tv.oboy.app.core.ui.PosterZoomOverlayExitAnimation
import tv.oboy.app.core.ui.TrackingListPickerDialog
import tv.oboy.app.core.ui.isLiquidGlassNativeTabBarSupported
import tv.oboy.app.core.ui.localizedContinueWatchingSubtitle
import tv.oboy.app.core.ui.oboy
import tv.oboy.app.core.ui.platformExitApp
import tv.oboy.app.features.addons.AddAddonResult
import tv.oboy.app.features.addons.AddonRepository
import tv.oboy.app.features.addons.enabledAddons
import tv.oboy.app.features.addons.isWaitingForFirstEnabledManifest
import tv.oboy.app.features.catalog.CatalogTarget
import tv.oboy.app.features.cloud.CloudLibraryContentType
import tv.oboy.app.features.cloud.CloudLibraryFile
import tv.oboy.app.features.cloud.CloudLibraryItem
import tv.oboy.app.features.cloud.CloudLibraryPlaybackResult
import tv.oboy.app.features.cloud.CloudLibraryPlaybackTargetLookupResult
import tv.oboy.app.features.cloud.CloudLibraryRepository
import tv.oboy.app.features.cloud.cloudLibraryDisplayArtworkUrl
import tv.oboy.app.features.cloud.playbackVideoId
import tv.oboy.app.features.cloud.providerPosterUrl
import tv.oboy.app.features.collection.CollectionRepository
import tv.oboy.app.features.collection.CollectionSyncService
import tv.oboy.app.features.details.MetaDetailsRepository
import tv.oboy.app.features.details.MetaScreenSettingsRepository
import tv.oboy.app.features.downloads.DownloadItem
import tv.oboy.app.features.downloads.DownloadSubtitles
import tv.oboy.app.features.downloads.DownloadsRepository
import tv.oboy.app.features.home.ContinueWatchingRewatchMarks
import tv.oboy.app.features.home.HomeCatalogSection
import tv.oboy.app.features.home.HomeCatalogSettingsRepository
import tv.oboy.app.features.home.HomeRepository
import tv.oboy.app.features.home.buildAddonCatalogRefreshSignature
import tv.oboy.app.features.home.buildHomeCatalogDefinitions
import tv.oboy.app.features.home.isRewatchRunCard
import tv.oboy.app.features.home.opensDetails
import tv.oboy.app.features.home.components.shouldBlurContinueWatchingArtwork
import tv.oboy.app.features.library.LibraryItem
import tv.oboy.app.features.library.LibraryMembershipLookup
import tv.oboy.app.features.library.LocalLibraryMembershipLookup
import tv.oboy.app.features.library.LibraryRepository
import tv.oboy.app.features.library.LibrarySection
import tv.oboy.app.features.library.rememberLibrarySectionTitleResolver
import tv.oboy.app.features.library.LibrarySortOption
import tv.oboy.app.features.library.LibrarySourceMode
import tv.oboy.app.features.library.LibraryStatusAutomation
import tv.oboy.app.features.library.PendingTrackingMembershipRemoval
import tv.oboy.app.features.library.TrackingMembershipRemovalConfirmationHost
import tv.oboy.app.features.library.executeTrackingMembershipOperation
import tv.oboy.app.features.library.librarySectionItemKey
import tv.oboy.app.features.library.showTrackingMembershipRewriteFeedback
import tv.oboy.app.features.library.toLibraryItem
import tv.oboy.app.features.library.toggleLibraryWithFeedback
import tv.oboy.app.features.library.toMetaPreview
import tv.oboy.app.features.membership.MemberAccessRepository
import tv.oboy.app.features.notifications.EpisodeReleaseNotificationsRepository
import tv.oboy.app.features.music.MusicPlayer
import tv.oboy.app.features.music.MusicDownloads
import tv.oboy.app.features.music.MusicUi
import tv.oboy.app.features.p2p.P2pSettingsRepository
import tv.oboy.app.features.usenet.UsenetPlayback
import tv.oboy.app.features.party.PartyEvent
import tv.oboy.app.features.party.PartyMedia
import tv.oboy.app.features.party.PartyRepository
import tv.oboy.app.features.party.PartyScreen
import tv.oboy.app.features.party.PartySync
import tv.oboy.app.features.player.ExternalPlayerIntentResult
import tv.oboy.app.features.player.externalPlaybackSession
import tv.oboy.app.features.player.infusePlaybackCallbacks
import tv.oboy.app.features.player.recordExternalPlaybackProgress
import tv.oboy.app.features.player.ExternalPlayerPlatform
import tv.oboy.app.features.player.PlayerLaunch
import tv.oboy.app.features.player.PlayerLaunchStore
import tv.oboy.app.features.player.PlayerSettingsRepository
import tv.oboy.app.features.player.SubtitleLanguageOption
import tv.oboy.app.features.player.prepareExternalPlayerLaunch
import tv.oboy.app.features.player.LockPlayerToLandscape
import tv.oboy.app.features.player.HidePlayerSystemBars
import tv.oboy.app.features.player.rememberExternalPlayerLauncher
import tv.oboy.app.features.profiles.ProfileRepository
import tv.oboy.app.features.settings.AccountSettingsScreen
import tv.oboy.app.features.settings.AddonsSettingsScreen
import tv.oboy.app.features.settings.ContinueWatchingSettingsScreen
import tv.oboy.app.features.settings.HomescreenSettingsScreen
import tv.oboy.app.features.settings.CatalogsSettingsScreen
import tv.oboy.app.features.settings.LicensesAttributionsSettingsScreen
import tv.oboy.app.features.settings.MetaScreenSettingsScreen
import tv.oboy.app.features.settings.PluginsSettingsScreen
import tv.oboy.app.features.settings.SupportersContributorsSettingsScreen
import tv.oboy.app.features.settings.ThemeSettingsRepository
import tv.oboy.app.features.streams.BingeGroupCacheRepository
import tv.oboy.app.features.streams.StreamAutoPlayPolicy
import tv.oboy.app.features.streams.StreamLaunch
import tv.oboy.app.features.streams.PlaybackAvailability
import tv.oboy.app.features.streams.rememberPlaybackAvailability
import tv.oboy.app.features.streams.StreamLaunchStore
import tv.oboy.app.features.streams.StreamsRepository
import tv.oboy.app.features.tracking.RewatchPromptHost
import tv.oboy.app.features.tracking.TrackingLibraryTab
import tv.oboy.app.features.tracking.TrackingMembershipApplyResult
import tv.oboy.app.features.tracking.TrackingProviderId
import tv.oboy.app.features.tracking.providerId
import tv.oboy.app.features.tracking.toggleTrackingLibraryMembership
import tv.oboy.app.features.updater.AppUpdaterHost
import tv.oboy.app.features.updater.AppUpdaterPlatform
import tv.oboy.app.features.updater.rememberAppUpdaterController
import tv.oboy.app.features.watched.WatchedRepository
import tv.oboy.app.features.watching.application.WatchingActions
import tv.oboy.app.features.watching.application.WatchingState
import tv.oboy.app.features.watching.application.canMarkWatched
import tv.oboy.app.features.watchprogress.ContinueWatchingItem
import tv.oboy.app.features.watchprogress.ContinueWatchingPreferencesRepository
import tv.oboy.app.features.watchprogress.ResumePromptRepository
import tv.oboy.app.features.watchprogress.WatchProgressRepository
import tv.oboy.app.features.watchprogress.WatchProgressSourceCoordinator
import tv.oboy.app.features.watchprogress.continueWatchingItemKey
import tv.oboy.app.features.watchprogress.nextUpDismissKey
import tv.oboy.app.features.watchprogress.toContinueWatchingItem
import tv.oboy.app.navigation.*
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import tv.oboy.app.features.servers.ServerRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import oboy.composeapp.generated.resources.*
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun MainAppContent(
    initialTab: AppScreenTab = AppScreenTab.Home,
    initialRoute: AppRoute = TabsRoute,
    useNativeNavigation: Boolean = false,
    useNativeTabBar: Boolean = false,
    useTabletFloatingTabBar: Boolean = false,
    ownsAppRuntime: Boolean = true,
    onNavigate: ((AppRoute, launchSingleTop: Boolean) -> Unit)? = null,
    onGoBack: (() -> Unit)? = null,
    onReplace: ((AppRoute) -> Unit)? = null,
    onActivate: ((AppScreenTab) -> Unit)? = null,
    onTabTitles: ((home: String, search: String, library: String, profile: String, switchProfile: String, addProfile: String) -> Unit)? = null,
    appGateController: AppGateController? = null,
    onRootContentReady: ((Boolean) -> Unit)? = null,
    onSwitchProfile: () -> Unit = {},
) {
        val navBackStack = rememberNavBackStack(navigationSavedStateConfiguration, initialRoute)
        val posterNavigation = remember { PosterNavigationState() }
        val posterTransitionEnabled by remember {
            MetaScreenSettingsRepository.ensureLoaded()
            MetaScreenSettingsRepository.uiState
        }.collectMappedAsState { it.posterTransitionEnabled }
        val posterNavigationEnabled = supportsPosterNavigationMotion &&
            posterTransitionEnabled && onNavigate == null
        val routeDisposalDecorator = remember {
            RouteDisposalNavEntryDecorator<NavKey> { key ->
                if (key is AppRoute) disposeRoute(key)
            }
        }
        val navController = remember(navBackStack, onNavigate, onGoBack, onReplace, posterNavigationEnabled) {
            OboyNavigator(
                backStack = navBackStack,
                onExternalNavigate = onNavigate,
                onExternalBack = onGoBack,
                onExternalReplace = onReplace,
                onLocalNavigate = if (posterNavigationEnabled) posterNavigation::navigate else null,
                onLocalPop = if (posterNavigationEnabled) posterNavigation::clear else null,
            )
        }
        val appUpdaterController = rememberAppUpdaterController()
        androidx.compose.runtime.LaunchedEffect(Unit) { tv.oboy.app.features.iptv.LiveTvBehaviour.startAutoRefresh() }
        androidx.compose.runtime.LaunchedEffect(navController) {
            tv.oboy.app.features.iptv.LiveTvPlayback.requests.collectLatest { channel ->
                tv.oboy.app.core.ui.OboyToastController.show(
                    if (channel.catchup != null) "Opening ${channel.catchup.title}…" else "Opening ${channel.name}…",
                    durationMillis = 1500L,
                )
                val choice = tv.oboy.app.features.iptv.LiveTvBehaviour.settings.value.failoverChoice
                val chosenByUser = tv.oboy.app.features.iptv.LiveTvPlayback.userChose
                val tries = if (choice == tv.oboy.app.features.iptv.FailoverChoice.SWITCH && !chosenByUser) {
                    listOf(channel) + channel.alternatives
                } else listOf(channel)
                var lastError: Throwable? = null
                for (candidate in tries) {
                    val resolved = try {
                        kotlinx.coroutines.withTimeout(20_000) {
                            tv.oboy.app.features.iptv.LiveTvRepository.resolve(candidate)
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        if (e is kotlinx.coroutines.TimeoutCancellationException) { lastError = e; continue } else throw e
                    } catch (e: Throwable) {
                        lastError = e
                        continue
                    }
                    val launch = PlayerLaunch(
                        profileId = tv.oboy.app.features.profiles.ProfileRepository.activeProfileId,
                        title = channel.catchup?.title ?: candidate.name,
                        sourceUrl = resolved.first,
                        sourceHeaders = resolved.second,
                        logo = candidate.logo,
                        poster = candidate.logo,
                        streamTitle = candidate.name,
                        streamSubtitle = candidate.group,
                        providerName = candidate.sourceName,
                        contentType = "tv",
                        videoId = "live:${candidate.id}",
                        parentMetaId = "live:${candidate.id}",
                        parentMetaType = "tv",
                    )
                    val launchId = PlayerLaunchStore.put(launch)
                    if (tv.oboy.app.features.iptv.LiveTvPlayback.replacePlayer) {
                        tv.oboy.app.features.iptv.LiveTvPlayback.replacePlayer = false
                        navController.popBackStack()
                    }
                    navController.navigate(PlayerRoute(launchId = launchId, title = launch.title))
                    return@collectLatest
                }
                tv.oboy.app.features.iptv.LiveTvPlayback.replacePlayer = false
                if (choice == tv.oboy.app.features.iptv.FailoverChoice.ASK && channel.alternatives.isNotEmpty()) {
                    tv.oboy.app.features.iptv.LiveTvBehaviour.ask(
                        tv.oboy.app.features.iptv.LiveTvBehaviour.Pending(channel, channel.alternatives, lastError?.message),
                    )
                    return@collectLatest
                }
                tv.oboy.app.core.ui.OboyToastController.show(
                    "Couldn't open ${channel.name}" + (lastError?.message?.let { ": $it" } ?: "."),
                    durationMillis = 4000L,
                )
            }
        }
        androidx.compose.runtime.LaunchedEffect(navController) {
            tv.oboy.app.features.recordings.Recordings.playRequests.collectLatest { file ->
                val launch = PlayerLaunch(
                    profileId = tv.oboy.app.features.profiles.ProfileRepository.activeProfileId,
                    title = file.name,
                    sourceUrl = file.path,
                    streamTitle = file.name,
                    providerName = "Recording",
                    contentType = "movie",
                    videoId = "recording:${file.name}",
                    parentMetaId = "recording:${file.name}",
                    parentMetaType = "movie",
                )
                val launchId = PlayerLaunchStore.put(launch)
                navController.navigate(PlayerRoute(launchId = launchId, title = launch.title))
            }
        }
        RewatchPromptHost()
        tv.oboy.app.features.sports.SportsPopupHost()
        tv.oboy.app.features.iptv.ProgrammeReminderHost()
        tv.oboy.app.features.iptv.LiveFailoverHost()
        tv.oboy.app.features.setup.SetupWizardHost()
        tv.oboy.app.features.auth.AccountSignInHost()
        tv.oboy.app.features.multiview.MultiviewHost()
        if (ownsAppRuntime) {
            remember {
                EpisodeReleaseNotificationsRepository.ensureLoaded()
            }
            remember {
                CollectionSyncService.startObserving()
            }
            remember {
                ProfileSettingsSync.startObserving()
            }
        }
        val hapticFeedback = LocalHapticFeedback.current
        val focusManager = LocalFocusManager.current
        val uriHandler = LocalUriHandler.current
        val coroutineScope = rememberCoroutineScope()
        var selectedTab by rememberSaveable(initialTab) { mutableStateOf(initialTab) }
        var searchFocusRequestCount by remember { mutableStateOf(0) }
        val homeScrollToTopRequests = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
        val searchScrollToTopRequests = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
        val musicScrollToTopRequests = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
        val searchListState = rememberLazyListState()
        val libraryScrollToTopRequests = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
        val settingsRootActionRequests = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
        val currentRoute = navBackStack.lastOrNull() as? AppRoute
        LaunchedEffect(currentRoute, posterNavigationEnabled) {
            val request = posterNavigation.active
            if (!posterNavigationEnabled || (request != null && currentRoute != request.to)) posterNavigation.clear()
        }
        LaunchedEffect(posterNavigation.active?.to) {
            posterNavigation.active?.to?.let { route ->
                MetaDetailsRepository.load(route.type, route.id)
            }
        }
        DisposableEffect(posterNavigation) {
            onDispose { posterNavigation.clear() }
        }
        val liquidGlassNativeTabBarEnabled by remember {
            ThemeSettingsRepository.liquidGlassNativeTabBarEnabled
        }.collectAsStateWithLifecycle()
        val liquidGlassNativeTabBarSupported = remember { isLiquidGlassNativeTabBarSupported() }
        var showExitConfirmation by rememberSaveable { mutableStateOf(false) }
        var selectedPosterActionTarget by remember { mutableStateOf<PosterActionTarget?>(null) }
        var selectedPosterAnchor by remember { mutableStateOf<PosterZoomAnchor?>(null) }
        val posterOverlayHazeState = rememberHazeState()
        var selectedContinueWatchingForActions by remember { mutableStateOf<ContinueWatchingItem?>(null) }
        var selectedContinueWatchingZoomAnchor by remember { mutableStateOf<PosterZoomAnchor?>(null) }
        val libraryDisintegrationRequests = remember { DisintegrationRequestController<String>() }
        val continueWatchingDisintegrationRequests = remember { DisintegrationRequestController<String>() }
        var requestedSettingsPageName by rememberSaveable { mutableStateOf<String?>(null) }
        var showLibraryListPicker by remember { mutableStateOf(false) }
        var pickerItem by remember { mutableStateOf<LibraryItem?>(null) }
        var pickerTitle by remember { mutableStateOf("") }
        var pickerTabs by remember { mutableStateOf<List<TrackingLibraryTab>>(emptyList()) }
        var pickerMembership by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
        var pickerPending by remember { mutableStateOf(false) }
        var pickerError by remember { mutableStateOf<String?>(null) }
        var pendingTrackingRemoval by remember { mutableStateOf<PendingTrackingMembershipRemoval?>(null) }
        val trackingListsUpdateFailedMessage = stringResource(Res.string.tracking_lists_update_failed)
        remember { AddonRepository.initialize() }
        val librarySourceMode by remember {
            LibraryRepository.ensureLoaded()
            LibraryRepository.uiState
        }.collectMappedAsState { it.sourceMode }
        val libraryUiStateForBadge by LibraryRepository.uiState.collectAsStateWithLifecycle()
        val showLibraryBadge by remember {
            PosterCardStyleRepository.ensureLoaded()
            PosterCardStyleRepository.uiState
        }.collectMappedAsState { it.showLibraryBadge }
        val libraryMembershipLookup = remember(libraryUiStateForBadge, showLibraryBadge) {
            if (showLibraryBadge) LibraryRepository.membershipLookup() else LibraryMembershipLookup.NONE
        }
        val authState by AuthRepository.state.collectAsStateWithLifecycle()
        val openPosterActions: (PosterActionTarget) -> Unit = { target ->
            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
            focusManager.clearFocus(force = true)
            selectedPosterAnchor = PosterZoomAnchorHolder.consume()
            coroutineScope.launch {
                withFrameNanos { }
                selectedPosterActionTarget = target
            }
        }
        val activeProfileIndex by ProfileRepository.state.collectMappedAsState { it.activeProfile?.profileIndex }
    val playerSettingsUiState by remember {
        PlayerSettingsRepository.ensureLoaded()
        PlayerSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val streamAutoPlayEnabled by PlayerSettingsRepository.uiState.collectMappedAsState(
        StreamAutoPlayPolicy::isEffectivelyEnabled,
    )
    var visiblePlayerEntries by remember { mutableIntStateOf(0) }
    var streamLandscapeLoadingVisible by remember(currentRoute) { mutableStateOf(false) }
    if (currentRoute is PlayerRoute || visiblePlayerEntries > 0 || streamLandscapeLoadingVisible) {
        LockPlayerToLandscape()
        HidePlayerSystemBars()
    }
    val p2pSettingsUiState by remember {
        P2pSettingsRepository.ensureLoaded()
        P2pSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    val watchedUiState by remember {
        WatchedRepository.ensureLoaded()
        WatchedRepository.uiState
    }.collectAsStateWithLifecycle()
    val fullyWatchedSeriesKeys by WatchedRepository.fullyWatchedSeriesKeys.collectAsStateWithLifecycle()
    val completedDownloads by remember {
        DownloadsRepository.ensureLoaded()
        DownloadsRepository.uiState
    }.collectMappedAsState { it.completedItems }
    val networkCondition by NetworkStatusRepository.uiState.collectMappedAsState { it.condition }
    val playbackAvailability = rememberPlaybackAvailability()
    val playbackUnavailableMessage = stringResource(Res.string.playback_unavailable_message)
    val downloadedProviderLabel = stringResource(Res.string.provider_downloaded)
    val externalPlayerNotConfiguredText = stringResource(Res.string.external_player_not_configured)
    val externalPlayerUnavailableText = stringResource(Res.string.external_player_unavailable)
    val externalPlayerFailedText = stringResource(Res.string.external_player_failed)
    val failedOpenBrowserText = stringResource(Res.string.settings_trakt_failed_open_browser)
    val cloudLibraryPlayFailedText = stringResource(Res.string.cloud_library_play_failed)
    val cloudLibraryPlayDisabledText = stringResource(Res.string.cloud_library_play_disabled)
    val cloudLibraryPlayNotConnectedText = stringResource(Res.string.cloud_library_play_not_connected)
    val nativeTabHomeTitle = stringResource(Res.string.compose_nav_home)
    val nativeTabSearchTitle = stringResource(Res.string.compose_nav_search)
    val nativeTabLibraryTitle = stringResource(Res.string.compose_nav_library)
    val nativeTabProfileTitle = stringResource(Res.string.compose_nav_profile)
    val nativeSwitchProfileTitle = stringResource(Res.string.compose_settings_root_switch_profile_title)
    val nativeAddProfileTitle = stringResource(Res.string.compose_profile_add_profile)
    val homescreenSettingsTitle = stringResource(Res.string.compose_settings_page_homescreen)
    val catalogsSettingsTitle = stringResource(Res.string.compose_settings_page_catalogs)
    val metaScreenSettingsTitle = stringResource(Res.string.compose_settings_page_meta_screen)
    val continueWatchingSettingsTitle = stringResource(Res.string.compose_settings_page_continue_watching)
    val debridSettingsTitle = stringResource(Res.string.compose_settings_page_debrid)
    val downloadsTitle = stringResource(Res.string.compose_settings_root_downloads_title)
    val calendarTitle = stringResource(Res.string.calendar_title)
    val addonsSettingsTitle = stringResource(Res.string.compose_settings_page_addons)
    val pluginsSettingsTitle = stringResource(Res.string.compose_settings_page_plugins)
    val accountSettingsTitle = stringResource(Res.string.compose_settings_page_account)
    val supportersSettingsTitle = stringResource(Res.string.compose_settings_page_supporters_contributors)
    val licensesSettingsTitle = stringResource(Res.string.compose_settings_page_licenses_attributions)
    val collectionsTitle = stringResource(Res.string.collections_header)
    val newCollectionTitle = stringResource(Res.string.collections_new)
    val detailsFallbackTitle = stringResource(Res.string.meta_section_details_title)
    val watchPartyTitle = stringResource(Res.string.party_title)
    val isRemoteLibrarySource = librarySourceMode != LibrarySourceMode.LOCAL
    val appContentGeneration = if (ownsAppRuntime && appGateController != null) {
        val generation by appGateController.contentGeneration.collectAsStateWithLifecycle()
        generation
    } else {
        0
    }
    var initialHomeReady by rememberSaveable(ownsAppRuntime, appContentGeneration) {
        mutableStateOf(!ownsAppRuntime)
    }
    var offlineLaunchRouteHandled by rememberSaveable { mutableStateOf(false) }
    var networkToastBaselineReady by rememberSaveable { mutableStateOf(false) }
    var lastNetworkToastCondition by rememberSaveable { mutableStateOf(NetworkCondition.Unknown.name) }
    var watchSourceReconnectPending by remember { mutableStateOf(false) }
    val serversRevision by remember {
        ServerRepository.ensureLoaded()
        ServerRepository.uiState
    }.collectMappedAsState { it.revision }

    val homeSourcesSettings = tv.oboy.app.features.home.HomeSources.settings.collectAsState().value
    LaunchedEffect(appContentGeneration, serversRevision, homeSourcesSettings) {
        if (!ownsAppRuntime) return@LaunchedEffect
        AddonRepository.uiState
            .map { state -> buildAddonCatalogRefreshSignature(state.addons) }
            .distinctUntilChanged()
            .collectLatest {
                val enabledAddons = AddonRepository.uiState.value.addons.enabledAddons()
                if (enabledAddons.isWaitingForFirstEnabledManifest()) return@collectLatest
                val definitions = withContext(Dispatchers.Default) {
                    buildHomeCatalogDefinitions(enabledAddons)
                }
                HomeCatalogSettingsRepository.syncCatalogs(enabledAddons, definitions)
                HomeRepository.refresh(enabledAddons, definitions = definitions)
            }
    }

    fun activateTab(tab: AppScreenTab) {
        if (useNativeNavigation && onActivate != null) {
            onActivate(tab)
        } else {
            selectedTab = tab
        }
    }

    fun handleRootTabClick(tab: AppScreenTab) {
        if (selectedTab != tab) {
            activateTab(tab)
            return
        }

        when (tab) {
            AppScreenTab.Home -> homeScrollToTopRequests.tryEmit(Unit)
            AppScreenTab.LiveTv -> Unit
            AppScreenTab.Music -> musicScrollToTopRequests.tryEmit(Unit)
            AppScreenTab.Search -> {
                searchFocusRequestCount++
                searchScrollToTopRequests.tryEmit(Unit)
            }
            AppScreenTab.Library -> libraryScrollToTopRequests.tryEmit(Unit)
            AppScreenTab.Settings -> settingsRootActionRequests.tryEmit(Unit)
        }
    }

    LaunchedEffect(
        liquidGlassNativeTabBarSupported,
        liquidGlassNativeTabBarEnabled,
        useNativeNavigation,
        onActivate,
        initialTab,
        currentRoute,
    ) {
        NativeTabBridge.requestedTabs.collectLatest { requestedTab ->
            val requestedAppTab = requestedTab.toAppScreenTab()
            if (
                useNativeNavigation &&
                currentRoute is TabsRoute &&
                requestedAppTab == selectedTab
            ) {
                handleRootTabClick(requestedAppTab)
            } else if (
                !useNativeNavigation &&
                liquidGlassNativeTabBarSupported &&
                liquidGlassNativeTabBarEnabled
            ) {
                handleRootTabClick(requestedAppTab)
            }
        }
    }

    LaunchedEffect(
        nativeTabHomeTitle,
        nativeTabSearchTitle,
        nativeTabLibraryTitle,
        nativeTabProfileTitle,
        nativeSwitchProfileTitle,
        nativeAddProfileTitle,
        onTabTitles,
    ) {
        NativeTabBridge.publishTabTitles(
            home = nativeTabHomeTitle,
            search = nativeTabSearchTitle,
            library = nativeTabLibraryTitle,
            profile = nativeTabProfileTitle,
        )
        onTabTitles?.invoke(
            nativeTabHomeTitle,
            nativeTabSearchTitle,
            nativeTabLibraryTitle,
            nativeTabProfileTitle,
            nativeSwitchProfileTitle,
            nativeAddProfileTitle,
        )
    }

    LaunchedEffect(initialTab) {
        snapshotFlow { selectedTab }.collectLatest { tab ->
            NativeTabBridge.publishSelectedTab(tab.toNativeNavigationTab())
            if (tab != AppScreenTab.Search) {
                searchFocusRequestCount = 0
            }
        }
    }

    LaunchedEffect(ownsAppRuntime) {
        if (!ownsAppRuntime) return@LaunchedEffect
        launch {
            MusicUi.tabRequests.collect {
                // Leave pages like Downloads that would cover the tab.
                while (navController.currentRoute !is TabsRoute) {
                    val covering = navController.currentRoute
                    if (!navController.popBackStack() || navController.currentRoute == covering) break
                }
                if (selectedTab != AppScreenTab.Music) activateTab(AppScreenTab.Music)
            }
        }
        MusicDownloads.resume()
        launch { MusicUi.libraryRequests.collect { activateTab(AppScreenTab.Library) } }
        launch {
            MusicUi.addonRequests.collect {
                activateTab(AppScreenTab.Settings)
                navController.navigate(AddonsSettingsRoute(addonsSettingsTitle)) { launchSingleTop = true }
            }
        }
    }

    LaunchedEffect(currentRoute is PlayerRoute) {
        if (currentRoute is PlayerRoute) MusicPlayer.yieldToVideo()
    }

    var profileSwitchLoading by remember { mutableStateOf(false) }

    val rootContentReady = !ownsAppRuntime || (initialHomeReady && !profileSwitchLoading)

    LaunchedEffect(
        rootContentReady,
        ownsAppRuntime,
        onRootContentReady,
    ) {
        if (ownsAppRuntime) {
            onRootContentReady?.invoke(rootContentReady)
        }
    }

    // The system tab bar sits above everything drawn here, so full-screen layers hide it.
    val sportsPage by tv.oboy.app.features.sports.SportsOverlay.page.collectAsStateWithLifecycle()
    val musicPlayerOpen by MusicUi.playerOpen.collectAsStateWithLifecycle()
    val guideOpen by tv.oboy.app.features.iptv.TvGuide.open.collectAsStateWithLifecycle()
    val setupOpen by tv.oboy.app.features.setup.SetupWizard.visible.collectAsStateWithLifecycle()
    val coveredByLayer = setupOpen || musicPlayerOpen || guideOpen || sportsPage != null || selectedPosterActionTarget != null || selectedContinueWatchingForActions != null
    LaunchedEffect(
        currentRoute,
        liquidGlassNativeTabBarSupported,
        liquidGlassNativeTabBarEnabled,
        initialHomeReady,
        profileSwitchLoading,
        useNativeNavigation,
        coveredByLayer,
    ) {
        val visible = !useNativeNavigation &&
            !coveredByLayer &&
            liquidGlassNativeTabBarSupported &&
            liquidGlassNativeTabBarEnabled &&
            initialHomeReady &&
            !profileSwitchLoading &&
            currentRoute is TabsRoute
        NativeTabBridge.publishTabBarVisible(visible)
    }

    DisposableEffect(Unit) {
        onDispose {
            NativeTabBridge.publishTabBarVisible(false)
        }
    }

    LaunchedEffect(appContentGeneration) {
        if (!ownsAppRuntime) return@LaunchedEffect
        NetworkStatusRepository.ensureStarted()
        LibraryStatusAutomation.ensureStarted()
        EpisodeReleaseNotificationsRepository.refreshAsync()
        kotlinx.coroutines.delay(5_000)
        initialHomeReady = true
    }

    LaunchedEffect(networkCondition) {
        if (!ownsAppRuntime) return@LaunchedEffect
        val condition = networkCondition
        if (!networkToastBaselineReady) {
            networkToastBaselineReady = true
            lastNetworkToastCondition = condition.name
            return@LaunchedEffect
        }

        val previousConditionName = lastNetworkToastCondition
        if (previousConditionName == condition.name) return@LaunchedEffect

        when (condition) {
            NetworkCondition.NoInternet -> {
                OboyToastController.show(getString(Res.string.network_no_internet_connection))
            }

            NetworkCondition.ServersUnreachable -> {
                OboyToastController.show(getString(Res.string.network_cannot_reach_servers))
            }

            NetworkCondition.Online -> {
                if (
                    previousConditionName == NetworkCondition.NoInternet.name ||
                    previousConditionName == NetworkCondition.ServersUnreachable.name
                ) {
                    MemberAccessRepository.refresh()
                    OboyToastController.show(getString(Res.string.network_back_online))
                }
            }

            NetworkCondition.Unknown,
            NetworkCondition.Checking,
            -> Unit
        }

        lastNetworkToastCondition = condition.name
    }

    LaunchedEffect(
        networkCondition,
        (authState as? AuthState.Authenticated)?.userId,
        activeProfileIndex,
    ) {
        if (!ownsAppRuntime) return@LaunchedEffect
        when (networkCondition) {
            NetworkCondition.NoInternet,
            NetworkCondition.ServersUnreachable,
            -> watchSourceReconnectPending = true

            NetworkCondition.Online -> {
                if (!watchSourceReconnectPending) return@LaunchedEffect

                val profileId = activeProfileIndex
                    ?: ProfileRepository.activeProfileId
                val authenticatedState = authState as? AuthState.Authenticated
                if (authenticatedState != null && !authenticatedState.isAnonymous) {
                    SyncManager.requestForegroundPull(profileId = profileId)
                    watchSourceReconnectPending = false
                } else {
                    val result = WatchProgressSourceCoordinator.refreshActiveSource(
                        profileId = profileId,
                        force = true,
                    )
                    if (result.succeeded) {
                        watchSourceReconnectPending = false
                    }
                }
            }

            NetworkCondition.Unknown,
            NetworkCondition.Checking,
            -> Unit
        }
    }

    LaunchedEffect(
        initialHomeReady,
        offlineLaunchRouteHandled,
        networkCondition,
        completedDownloads,
    ) {
        if (!ownsAppRuntime) return@LaunchedEffect
        if (!initialHomeReady || offlineLaunchRouteHandled) return@LaunchedEffect

        when (networkCondition) {
            NetworkCondition.Unknown,
            NetworkCondition.Checking,
            -> return@LaunchedEffect

            NetworkCondition.Online -> {
                offlineLaunchRouteHandled = true
            }

            NetworkCondition.NoInternet,
            NetworkCondition.ServersUnreachable,
            -> {
                offlineLaunchRouteHandled = true
                val hasPlayableDownload = completedDownloads.any {
                    DownloadsRepository.playableLocalFileUri(it) != null
                }
                if (hasPlayableDownload) {
                    activateTab(AppScreenTab.Library)
                    navController.navigate(DownloadsRoute(downloadsTitle)) {
                        launchSingleTop = true
                    }
                }
            }
        }
    }

    LaunchedEffect(authState, activeProfileIndex) {
        if (!ownsAppRuntime) return@LaunchedEffect
        val authenticatedState = authState as? AuthState.Authenticated
        val activeProfileId = activeProfileIndex
        val syncProfileId = activeProfileId?.takeIf {
            authenticatedState != null && !authenticatedState.isAnonymous
        }
        syncProfileId?.let(SyncManager::pullAllForProfile)
        try {
            AppForegroundMonitor.events().collect { visibility ->
                when (visibility) {
                    AppVisibility.Foreground -> {
                        UsenetRepository.onAppForegrounded()
                        NetworkStatusRepository.requestForegroundRefresh()
                        DeviceSessionRegistration.registerIfAuthenticated()
                        MemberAccessRepository.refreshIfStale()
                        if (syncProfileId != null) {
                            SyncManager.startPeriodicOboySyncPull(syncProfileId)
                            SyncManager.requestForegroundPull(syncProfileId)
                        } else {
                            SyncManager.stopPeriodicOboySyncPull()
                        }
                    }
                    AppVisibility.Background -> {
                        // The engine stops unless a session plays; a player in the background keeps it.
                        UsenetRepository.onAppBackgrounded()
                        SyncManager.stopPeriodicOboySyncPull()
                    }
                }
            }
        } finally {
            SyncManager.stopPeriodicOboySyncPull()
        }
    }
    var resumePromptItem by remember { mutableStateOf<ContinueWatchingItem?>(null) }
    var lastExternalPlayerLaunch by remember { mutableStateOf<PlayerLaunch?>(null) }
    var lastExternalContentEndSeconds by remember { mutableStateOf<Double?>(null) }
    val activePlaybackProfileId = activeProfileIndex ?: ProfileRepository.activeProfileId
    val launchExternalPlayer = rememberExternalPlayerLauncher { result ->
        // Back from the external player: nothing plays its Usenet session any more.
        UsenetPlayback.release(lastExternalPlayerLaunch?.sourceUrl)
        if (result != null) {
            val fallbackSession = lastExternalPlayerLaunch?.externalPlaybackSession()
            coroutineScope.launch {
                recordExternalPlaybackProgress(
                    result = result,
                    fallbackSession = fallbackSession,
                    startPositionMs = result.startPositionMs.takeIf { it > 0L }
                        ?: lastExternalPlayerLaunch?.initialPositionMs
                        ?: 0L,
                    contentEndSeconds = result.contentEndSeconds ?: lastExternalContentEndSeconds,
                )
                result.callbackId?.let(infusePlaybackCallbacks::consume)
            }
        }
    }
    val continueWatchingPreferencesUiState by remember {
        ContinueWatchingPreferencesRepository.ensureLoaded()
        ContinueWatchingPreferencesRepository.uiState
    }.collectAsStateWithLifecycle()
    val showResumePromptOnLaunch by ContinueWatchingPreferencesRepository.uiState.collectMappedAsState {
        it.showResumePromptOnLaunch
    }

    LaunchedEffect(
        initialHomeReady,
        profileSwitchLoading,
        activeProfileIndex,
        showResumePromptOnLaunch,
    ) {
        if (!ownsAppRuntime) return@LaunchedEffect
        if (!initialHomeReady || profileSwitchLoading) return@LaunchedEffect
        if (resumePromptItem != null) return@LaunchedEffect
        if (currentRoute is StreamRoute || currentRoute is PlayerRoute || currentRoute is PartyRoute) return@LaunchedEffect
        if (showResumePromptOnLaunch) {
            resumePromptItem = ResumePromptRepository.consumeResumePrompt()
        }
    }

    LaunchedEffect(currentRoute) {
        val inPlaybackFlow = currentRoute is StreamRoute || currentRoute is PlayerRoute || currentRoute is PartyRoute
        if (inPlaybackFlow) {
            resumePromptItem = null
        }
    }

        LaunchedEffect(navController) {
            if (!ownsAppRuntime) return@LaunchedEffect
            AppDeepLinkRepository.pendingDeepLink.collectLatest { deepLink ->
                when (deepLink) {
                    is AppDeepLink.Meta -> {
                        activateTab(AppScreenTab.Home)
                        val routeTitle = runCatching {
                            MetaDetailsRepository.fetch(deepLink.type, deepLink.id)?.name
                        }.getOrNull().orEmpty().ifBlank { detailsFallbackTitle }
                        navController.navigate(
                            DetailRoute(
                                type = deepLink.type,
                                id = deepLink.id,
                                title = routeTitle,
                            )
                        ) {
                            launchSingleTop = true
                        }
                        AppDeepLinkRepository.markConsumed(deepLink)
                    }

                    is AppDeepLink.AddonInstall -> {
                        activateTab(AppScreenTab.Settings)
                        navController.navigate(AddonsSettingsRoute(addonsSettingsTitle)) {
                            launchSingleTop = true
                        }
                        OboyToastController.show(getString(Res.string.addons_modal_checking_title))
                        AddonRepository.initialize()
                        when (val result = AddonRepository.addAddon(deepLink.manifestUrl)) {
                            is AddAddonResult.Success -> {
                                OboyToastController.show(
                                    getString(Res.string.addons_modal_success_message, result.manifest.name),
                                )
                            }

                            is AddAddonResult.TrackingConsentRequired -> {
                                AddonRepository.requestTrackingConsent(result.manifest)
                            }

                            is AddAddonResult.Error -> {
                                OboyToastController.show(result.message)
                            }
                        }
                        AppDeepLinkRepository.markConsumed(deepLink)
                    }

                    AppDeepLink.Downloads -> {
                        activateTab(AppScreenTab.Library)
                        navController.navigate(DownloadsRoute(downloadsTitle)) {
                            launchSingleTop = true
                        }
                        AppDeepLinkRepository.markConsumed(deepLink)
                    }

                    is AppDeepLink.Party -> {
                        appGateController?.appReady?.first { it }
                        navController.navigate(PartyRoute(code = deepLink.code, title = watchPartyTitle)) {
                            launchSingleTop = true
                        }
                        AppDeepLinkRepository.markConsumed(deepLink)
                    }

                    null -> Unit
                }
            }
        }

        suspend fun openExternalPlayback(launch: PlayerLaunch): Boolean {
            lastExternalPlayerLaunch = launch

            val bingeGroup = launch.bingeGroup
            if (bingeGroup != null && launch.parentMetaId.isNotBlank()) {
                BingeGroupCacheRepository.save(launch.parentMetaId, bingeGroup)
            }

            val baseRequest = launch.toExternalPlayerPlaybackRequest()
            val shouldForwardSubtitles = playerSettingsUiState.externalPlayerForwardSubtitles &&
                !playerSettingsUiState.preferredSubtitleLanguage.equals(SubtitleLanguageOption.NONE, ignoreCase = true)
            val shouldSendSkipSegments = playerSettingsUiState.externalPlayerSendSkipSegments
            if (shouldForwardSubtitles) {
                StreamsRepository.setOverlayVisible(true, getString(Res.string.streams_loading_subtitles))
            } else if (shouldSendSkipSegments) {
                StreamsRepository.setOverlayVisible(true, getString(Res.string.streams_loading_skip_segments))
            }
            val enrichedRequest = prepareExternalPlayerLaunch(
                request = baseRequest,
                type = launch.contentType ?: launch.parentMetaType,
                videoId = launch.videoId ?: launch.parentMetaId,
                contentId = launch.parentMetaId,
                forwardSubtitles = playerSettingsUiState.externalPlayerForwardSubtitles,
                sendSkipSegments = shouldSendSkipSegments,
                preferredLanguage = playerSettingsUiState.preferredSubtitleLanguage,
                secondaryLanguage = playerSettingsUiState.secondaryPreferredSubtitleLanguage,
                subtitleExtras = launch.subtitleExtras,
                onOverlayMessage = { message -> StreamsRepository.setOverlayVisible(true, message) },
            )
            StreamsRepository.setOverlayVisible(false)
            lastExternalContentEndSeconds = enrichedRequest.contentEndSeconds
            return when (
                val intentResult = ExternalPlayerPlatform.buildIntent(
                    request = enrichedRequest,
                    playerId = playerSettingsUiState.externalPlayerId,
                )
            ) {
                is ExternalPlayerIntentResult.Success -> {
                    val launched = launchExternalPlayer(intentResult)
                    if (!launched) {
                        OboyToastController.show(externalPlayerFailedText)
                    }
                    launched
                }
                ExternalPlayerIntentResult.NotConfigured -> {
                    OboyToastController.show(externalPlayerNotConfiguredText)
                    false
                }
                ExternalPlayerIntentResult.Failed -> {
                    OboyToastController.show(externalPlayerFailedText)
                    false
                }
            }.also { launched ->
                // A Usenet session opened for a player that never started has no owner.
                if (!launched) UsenetPlayback.release(launch.sourceUrl)
            }
        }

        fun openDownloadedItem(item: DownloadItem) {
            item.musicTrack?.let { return MusicPlayer.play(listOf(it)) }
            val sourceUrl = DownloadsRepository.playableLocalFileUri(item) ?: return
            val resumeEntry = item.videoId
                .takeIf { it.isNotBlank() }
                ?.let(WatchProgressRepository::progressForVideo)
                ?.takeIf { it.isResumable }

            val playerLaunch = PlayerLaunch(
                profileId = activePlaybackProfileId,
                title = item.title,
                sourceUrl = sourceUrl,
                sourceHeaders = emptyMap(),
                sourceResponseHeaders = emptyMap(),
                externalSubtitles = DownloadSubtitles.localSubtitles(sourceUrl),
                streamType = null,
                logo = item.logo,
                poster = item.poster,
                background = item.background,
                seasonNumber = item.seasonNumber,
                episodeNumber = item.episodeNumber,
                episodeTitle = item.episodeTitle,
                episodeThumbnail = item.episodeThumbnail,
                streamTitle = item.streamTitle,
                streamSubtitle = item.streamSubtitle,
                providerName = item.providerName,
                providerAddonId = item.providerAddonId,
                contentType = item.contentType,
                videoId = item.videoId,
                parentMetaId = item.parentMetaId,
                parentMetaType = item.parentMetaType,
                initialPositionMs = resumeEntry?.lastPositionMs?.takeIf { it > 0L } ?: 0L,
                initialProgressFraction = resumeEntry?.progressFraction?.takeIf { it > 0f },
            )
            if (playerSettingsUiState.externalPlayerEnabled) {
                coroutineScope.launch { openExternalPlayback(playerLaunch) }
                return
            }
            val launchId = PlayerLaunchStore.put(playerLaunch)
            navController.navigate(PlayerRoute(launchId = launchId, title = playerLaunch.title))
        }

        androidx.compose.runtime.LaunchedEffect(navController) {
            tv.oboy.app.features.library.LibraryDownloadPlayback.requests.collectLatest { openDownloadedItem(it) }
        }

        fun openExternalStreamUrl(url: String): Boolean {
            val opened = runCatching {
                uriHandler.openUri(url)
            }.isSuccess
            if (!opened) {
                OboyToastController.show(failedOpenBrowserText)
            }
            return opened
        }

        suspend fun launchCloudLibraryFile(
            item: CloudLibraryItem,
            file: CloudLibraryFile,
            resumePositionMs: Long? = null,
            resumeProgressFraction: Float? = null,
            startFromBeginning: Boolean = false,
        ): Boolean {
            return when (
                val resolved = CloudLibraryRepository.resolvePlayback(
                    item = item,
                    file = file,
                )
            ) {
                is CloudLibraryPlaybackResult.Success -> {
                    val playbackTitle = resolved.filename
                        ?.takeIf { it.isNotBlank() }
                        ?: file.name.ifBlank { item.name }
                    val playerLaunch = PlayerLaunch(
                        profileId = activePlaybackProfileId,
                        title = playbackTitle,
                        sourceUrl = resolved.url,
                        streamTitle = playbackTitle,
                        streamSubtitle = item.name.takeIf { it != playbackTitle },
                        providerName = item.providerName,
                        providerAddonId = "cloud:${item.providerId}",
                        poster = item.providerPosterUrl(),
                        contentType = CloudLibraryContentType,
                        videoId = item.playbackVideoId(file),
                        parentMetaId = item.stableKey,
                        parentMetaType = CloudLibraryContentType,
                        initialPositionMs = if (startFromBeginning) 0L else (resumePositionMs ?: 0L),
                        initialProgressFraction = if (startFromBeginning) null else resumeProgressFraction,
                    )
                    if (playerSettingsUiState.externalPlayerEnabled) {
                        openExternalPlayback(playerLaunch)
                        true
                    } else {
                        val launchId = PlayerLaunchStore.put(playerLaunch)
                        navController.navigate(PlayerRoute(launchId = launchId, title = playerLaunch.title))
                        true
                    }
                }

                else -> false
            }
        }

        fun launchPlaybackWithDownloadPreference(
            type: String,
            videoId: String,
            parentMetaId: String,
            parentMetaType: String,
            title: String,
            logo: String?,
            poster: String?,
            background: String?,
            seasonNumber: Int?,
            episodeNumber: Int?,
            episodeTitle: String?,
            episodeThumbnail: String?,
            pauseDescription: String?,
            resumePositionMs: Long?,
            resumeProgressFraction: Float?,
            manualSelection: Boolean,
            startFromBeginning: Boolean,
        ) {
            val targetResumePositionMs = if (startFromBeginning) 0L else (resumePositionMs ?: 0L)
            val targetResumeProgressFraction = if (startFromBeginning) null else resumeProgressFraction

            if (!manualSelection) {
                val downloadedItem = DownloadsRepository.findPlayableDownload(
                    parentMetaId = parentMetaId,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    videoId = videoId,
                )
                val localSourceUrl = downloadedItem?.let(DownloadsRepository::playableLocalFileUri)
                if (!localSourceUrl.isNullOrBlank()) {
                    val playerLaunch = PlayerLaunch(
                        profileId = activePlaybackProfileId,
                        title = title,
                        sourceUrl = localSourceUrl,
                        sourceHeaders = emptyMap(),
                        sourceResponseHeaders = emptyMap(),
                        externalSubtitles = DownloadSubtitles.localSubtitles(localSourceUrl),
                        logo = logo,
                        poster = poster,
                        background = background,
                        seasonNumber = seasonNumber,
                        episodeNumber = episodeNumber,
                        episodeTitle = episodeTitle,
                        episodeThumbnail = episodeThumbnail,
                        streamTitle = downloadedItem.streamTitle.ifBlank { title },
                        streamSubtitle = downloadedItem.streamSubtitle,
                        pauseDescription = pauseDescription,
                        providerName = downloadedItem.providerName.ifBlank { downloadedProviderLabel },
                        providerAddonId = downloadedItem.providerAddonId,
                        contentType = type,
                        videoId = videoId,
                        parentMetaId = parentMetaId,
                        parentMetaType = parentMetaType,
                        initialPositionMs = targetResumePositionMs,
                        initialProgressFraction = targetResumeProgressFraction,
                    )
                    if (playerSettingsUiState.externalPlayerEnabled) {
                        coroutineScope.launch { openExternalPlayback(playerLaunch) }
                        return
                    }
                    val launchId = PlayerLaunchStore.put(playerLaunch)
                    navController.navigate(PlayerRoute(launchId = launchId, title = playerLaunch.title))
                    return
                }
            }

            if (!PlaybackAvailability.current().canStream(type, videoId)) {
                OboyToastController.show(playbackUnavailableMessage)
                return
            }

            val streamLaunchId = StreamLaunchStore.put(
                StreamLaunch(
                    profileId = activePlaybackProfileId,
                    type = type,
                    videoId = videoId,
                    parentMetaId = parentMetaId,
                    parentMetaType = parentMetaType,
                    title = title,
                    logo = logo,
                    poster = poster,
                    background = background,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    episodeTitle = episodeTitle,
                    episodeThumbnail = episodeThumbnail,
                    pauseDescription = pauseDescription,
                    resumePositionMs = if (startFromBeginning) 0L else resumePositionMs,
                    resumeProgressFraction = targetResumeProgressFraction,
                    manualSelection = manualSelection,
                    startFromBeginning = startFromBeginning,
                ),
            )
            navController.navigate(
                StreamRoute(launchId = streamLaunchId, title = title),
            )
        }

        fun openPartyMedia(media: PartyMedia) {
            if (navController.currentRoute is PlayerRoute) navController.popBackStack()
            val resumePositionMs = PartyRepository.playback.value
                ?.takeIf { it.mediaKey == null || it.mediaKey == media.key }
                ?.let { PartySync.expectedPositionMs(it, PartyRepository.nowMs()) }
            launchPlaybackWithDownloadPreference(
                type = media.type,
                videoId = media.videoId ?: media.metaId,
                parentMetaId = media.metaId,
                parentMetaType = media.metaType,
                title = media.title,
                logo = media.logo,
                poster = media.poster,
                background = media.background,
                seasonNumber = media.season,
                episodeNumber = media.episode,
                episodeTitle = media.episodeTitle,
                episodeThumbnail = null,
                pauseDescription = null,
                resumePositionMs = resumePositionMs,
                resumeProgressFraction = null,
                manualSelection = true,
                startFromBeginning = resumePositionMs == null,
            )
        }

        val onPlay: ContentPlayAction =
            { type, videoId, parentMetaId, parentMetaType, title, logo, poster, background, seasonNumber, episodeNumber, episodeTitle, episodeThumbnail, pauseDescription, resumePositionMs ->
                launchPlaybackWithDownloadPreference(
                    type = type,
                    videoId = videoId,
                    parentMetaId = parentMetaId,
                    parentMetaType = parentMetaType,
                    title = title,
                    logo = logo,
                    poster = poster,
                    background = background,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    episodeTitle = episodeTitle,
                    episodeThumbnail = episodeThumbnail,
                    pauseDescription = pauseDescription,
                    resumePositionMs = resumePositionMs,
                    resumeProgressFraction = null,
                    manualSelection = false,
                    startFromBeginning = false,
                )
            }

        val onPlayManually: ContentPlayAction =
            { type, videoId, parentMetaId, parentMetaType, title, logo, poster, background, seasonNumber, episodeNumber, episodeTitle, episodeThumbnail, pauseDescription, resumePositionMs ->
                launchPlaybackWithDownloadPreference(
                    type = type,
                    videoId = videoId,
                    parentMetaId = parentMetaId,
                    parentMetaType = parentMetaType,
                    title = title,
                    logo = logo,
                    poster = poster,
                    background = background,
                    seasonNumber = seasonNumber,
                    episodeNumber = episodeNumber,
                    episodeTitle = episodeTitle,
                    episodeThumbnail = episodeThumbnail,
                    pauseDescription = pauseDescription,
                    resumePositionMs = resumePositionMs,
                    resumeProgressFraction = null,
                    manualSelection = true,
                    startFromBeginning = false,
                )
            }

        LaunchedEffect(Unit) {
            if (!ownsAppRuntime) return@LaunchedEffect
            PartyRepository.events.collect { event ->
                val message = when (event) {
                    is PartyEvent.MemberJoined -> getString(Res.string.party_member_joined, event.name)
                    is PartyEvent.MemberLeft -> getString(Res.string.party_member_left, event.name)
                    PartyEvent.Removed -> getString(Res.string.party_removed)
                    PartyEvent.Ended -> getString(Res.string.party_ended)
                    is PartyEvent.MediaChanged -> getString(Res.string.party_media_changed, event.media.title)
                    is PartyEvent.ControlChanged -> getString(
                        if (event.hostOnly) Res.string.party_control_host_only else Res.string.party_control_everyone,
                    )
                }
                OboyToastController.show(message)
            }
        }

        val onCatalogClick: (HomeCatalogSection) -> Unit = { section ->
            val launchId = CatalogLaunchStore.put(
                CatalogLaunch(
                    title = section.title,
                    subtitle = section.subtitle,
                    target = section.target,
                ),
            )
            navController.navigate(
                CatalogRoute(
                    launchId = launchId,
                    title = section.title,
                    subtitle = section.subtitle,
                ),
            )
        }

        val librarySectionSubtitle = when (librarySourceMode) {
            LibrarySourceMode.LOCAL -> stringResource(Res.string.compose_catalog_subtitle_library)
            LibrarySourceMode.TRAKT -> stringResource(Res.string.compose_catalog_subtitle_trakt_library)
            LibrarySourceMode.SIMKL -> stringResource(Res.string.compose_catalog_subtitle_simkl_library)
                                    LibrarySourceMode.MDBLIST -> stringResource(Res.string.library_mdblist_title)
        }

        val resolveLibrarySectionTitle = rememberLibrarySectionTitleResolver()

        val onLibrarySectionViewAllClick: (LibrarySection, LibrarySortOption) -> Unit = { section, sortOption ->
            val sectionTitle = resolveLibrarySectionTitle(section.type, section.displayTitle)
            val launchId = CatalogLaunchStore.put(
                CatalogLaunch(
                    title = sectionTitle,
                    subtitle = librarySectionSubtitle,
                    target = CatalogTarget.Library(
                        contentType = section.items.firstOrNull()?.type ?: "movie",
                        sectionType = section.type,
                        sortOption = sortOption,
                    ),
                ),
            )
            navController.navigate(
                CatalogRoute(
                    launchId = launchId,
                    title = sectionTitle,
                    subtitle = librarySectionSubtitle,
                ),
            )
        }

        fun canPlayContinueWatching(item: ContinueWatchingItem): Boolean =
            item.isCloudLibraryContinueWatchingItem() || playbackAvailability.canPlay(
                type = item.parentMetaType,
                videoId = item.videoId,
                parentMetaId = item.parentMetaId,
                seasonNumber = item.seasonNumber,
                episodeNumber = item.episodeNumber,
            )

        fun canSelectContinueWatchingStreams(item: ContinueWatchingItem): Boolean =
            !item.isCloudLibraryContinueWatchingItem() &&
                playbackAvailability.canStream(item.parentMetaType, item.videoId)

        val openContinueWatching: (ContinueWatchingItem, Boolean, Boolean) -> Unit = { item, manualSelection, startFromBeginning ->
            resumePromptItem = null
            if (item.isCloudLibraryContinueWatchingItem()) {
                coroutineScope.launch {
                    when (
                        val lookup = CloudLibraryRepository.findPlaybackTargetForProgressResult(
                            contentId = item.parentMetaId,
                            videoId = item.videoId,
                        )
                    ) {
                        is CloudLibraryPlaybackTargetLookupResult.Found -> {
                            val launched = launchCloudLibraryFile(
                                item = lookup.target.item,
                                file = lookup.target.file,
                                resumePositionMs = item.resumePositionMs,
                                resumeProgressFraction = item.resumeProgressFraction,
                                startFromBeginning = startFromBeginning,
                            )
                            if (!launched) {
                                OboyToastController.show(cloudLibraryPlayFailedText)
                            }
                        }

                        CloudLibraryPlaybackTargetLookupResult.Disabled -> {
                            OboyToastController.show(cloudLibraryPlayDisabledText)
                        }

                        is CloudLibraryPlaybackTargetLookupResult.NotConnected -> {
                            val providerName = lookup.providerName?.takeIf { it.isNotBlank() }
                            OboyToastController.show(
                                providerName?.let { name ->
                                    getString(Res.string.cloud_library_play_provider_not_connected, name)
                                }
                                    ?: cloudLibraryPlayNotConnectedText,
                            )
                        }

                        CloudLibraryPlaybackTargetLookupResult.NotFound -> {
                            OboyToastController.show(cloudLibraryPlayFailedText)
                        }
                    }
                }
            } else {
                launchPlaybackWithDownloadPreference(
                    type = item.parentMetaType,
                    videoId = item.videoId,
                    parentMetaId = item.parentMetaId,
                    parentMetaType = item.parentMetaType,
                    title = item.title,
                    logo = item.logo,
                    poster = item.poster,
                    background = item.playbackBackground(),
                    seasonNumber = item.seasonNumber,
                    episodeNumber = item.episodeNumber,
                    episodeTitle = item.episodeTitle,
                    episodeThumbnail = item.episodeThumbnail,
                    pauseDescription = item.pauseDescription,
                    resumePositionMs = item.resumePositionMs,
                    resumeProgressFraction = item.resumeProgressFraction,
                    manualSelection = manualSelection,
                    startFromBeginning = startFromBeginning,
                )
            }
        }

        val onContinueWatchingClick: (ContinueWatchingItem) -> Unit = { item ->
            if (
                !item.isCloudLibraryContinueWatchingItem() &&
                continueWatchingPreferencesUiState.clickAction.opensDetails(item)
            ) {
                navController.navigate(item.toContinueWatchingDetailRoute())
            } else {
                openContinueWatching(item, false, false)
            }
        }

        val onContinueWatchingStartFromBeginning: (ContinueWatchingItem) -> Unit = { item ->
            openContinueWatching(item, false, true)
        }

        val onContinueWatchingPlayManually: (ContinueWatchingItem) -> Unit = { item ->
            openContinueWatching(item, true, false)
        }

        val onContinueWatchingRemove: (ContinueWatchingItem) -> Unit = { item ->
            continueWatchingDisintegrationRequests.arm(continueWatchingItemKey(item))
            // A card of a run the account is in is dropped by closing the session: that takes it out
            // of the row on every device and keeps the watch history, which a local key cannot do.
            // Only the run's own card ends the run on the account. The row places cards with the
            // optimistic runs too, so the card is matched against the same list.
            val accountRuns = SimklSyncRepository.state.value.snapshot.rewatchRuns
            val run = if (
                item.isNextUp &&
                isRewatchRunCard(
                    runs = ContinueWatchingRewatchMarks.rowRuns(accountRuns),
                    contentId = item.parentMetaId,
                    seedSeason = item.nextUpSeedSeasonNumber,
                    seedEpisode = item.nextUpSeedEpisodeNumber,
                )
            ) {
                accountRuns.firstOrNull { run -> run.matches(item.parentMetaId) }
            } else {
                null
            }
            if (run != null) {
                val closeProfileId = ProfileRepository.activeProfileId
                coroutineScope.launch {
                    val snapshot = SimklSyncRepository.state.value.snapshot
                    val media = snapshot.mediaReference(
                        contentId = run.contentId,
                        contentType = "series",
                    )
                    if (!SimklMutationRepository.closeRunningRewatchSession(media)) return@launch
                    // A close is not a dismissal: a later run of the same title must be able to show up
                    // again. So every dismissal saved under any id form of the run goes, the card's
                    // own one included, and only for the profile that asked for the close.
                    if (ProfileRepository.activeProfileId != closeProfileId) return@launch
                    (run.matchKeys + item.parentMetaId)
                        .map(String::trim)
                        .filter(String::isNotEmpty)
                        .distinct()
                        .forEach(ContinueWatchingPreferencesRepository::removeDismissedNextUpKeysForContent)
                }
            } else if (item.isNextUp) {
                ContinueWatchingPreferencesRepository.addDismissedNextUpKey(
                    nextUpDismissKey(
                        item.parentMetaId,
                        item.nextUpSeedSeasonNumber,
                        item.nextUpSeedEpisodeNumber,
                    ),
                )
            } else {
                WatchProgressRepository.removeProgress(contentId = item.parentMetaId)
            }
        }

        val onContinueWatchingMarkWatched: (ContinueWatchingItem) -> Unit = { item ->
            continueWatchingDisintegrationRequests.arm(continueWatchingItemKey(item))
            ContinueWatchingRewatchMarks.recordMark(item)
            WatchingActions.markContinueWatchingWatched(item)
        }

        val onContinueWatchingLongPress: (ContinueWatchingItem) -> Unit = { item ->
            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
            val zoomAnchor = PosterZoomAnchorHolder.consume()
            selectedContinueWatchingZoomAnchor = zoomAnchor
            selectedContinueWatchingForActions = item
        }

        AppUpdaterHost(
            controller = appUpdaterController,
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.oboy.colors.background),
            ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (selectedPosterActionTarget != null || selectedContinueWatchingZoomAnchor != null) {
                            Modifier.hazeSource(state = posterOverlayHazeState)
                        } else {
                            Modifier
                        },
                    )
                    .background(MaterialTheme.oboy.colors.background),
            ) {
            val verticalBarPadding = LocalVerticalBarPadding.current
            val drawsUnderVerticalBar = currentRoute.drawsUnderVerticalBar(selectedTab)
            SharedTransitionLayout {
                CompositionLocalProvider(
                    LocalPosterClickAnchor provides if (posterNavigationEnabled) posterNavigation::prepare else null,
                    LocalUseNativeNavigation provides useNativeNavigation,
                    LocalNativeNavigationBarHidden provides (currentRoute?.hidesNavigationBar == true),
                    LocalVerticalBarPadding provides if (drawsUnderVerticalBar) verticalBarPadding else PaddingValues(),
                    LocalLibraryMembershipLookup provides libraryMembershipLookup,
                ) {
                NavDisplay(
                    backStack = navBackStack,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(if (drawsUnderVerticalBar) PaddingValues() else verticalBarPadding),
                    onBack = { navController.popBackStack() },
                    entryDecorators = listOf(
                        rememberSaveableStateHolderNavEntryDecorator<NavKey>(),
                        routeDisposalDecorator,
                    ),
                    sharedTransitionScope = this@SharedTransitionLayout,
                    entryProvider = entryProvider<NavKey> {
                entry<TabsRoute> {
                    MainTabsDestination(
                        selectedTab = selectedTab,
                        initialHomeReady = initialHomeReady,
                        rootRouteActive = currentRoute is TabsRoute,
                        useTabletFloatingTabBar = useTabletFloatingTabBar,
                        useNativeNavigation = useNativeNavigation,
                        useNativeTabBar = useNativeTabBar,
                        liquidGlassNativeTabBarSupported = liquidGlassNativeTabBarSupported,
                        liquidGlassNativeTabBarEnabled = liquidGlassNativeTabBarEnabled,
                        requests = remember(
                            homeScrollToTopRequests,
                            searchScrollToTopRequests,
                            musicScrollToTopRequests,
                            libraryScrollToTopRequests,
                            settingsRootActionRequests,
                        ) {
                            AppTabRequests(
                                homeScrollToTopRequests = homeScrollToTopRequests,
                                searchScrollToTopRequests = searchScrollToTopRequests,
                                musicScrollToTopRequests = musicScrollToTopRequests,
                                libraryScrollToTopRequests = libraryScrollToTopRequests,
                                settingsRootActionRequests = settingsRootActionRequests,
                            )
                        },
                        state = remember(
                            searchListState,
                            appContentGeneration,
                            activeProfileIndex,
                            searchFocusRequestCount,
                            currentRoute is TabsRoute,
                            libraryDisintegrationRequests.current,
                            continueWatchingDisintegrationRequests.current,
                            requestedSettingsPageName,
                        ) {
                            AppTabState(
                                searchListState = searchListState,
                                homeContentGeneration = appContentGeneration,
                                profileId = activeProfileIndex,
                                searchFocusRequestCount = searchFocusRequestCount,
                                rootActionsEnabled = currentRoute is TabsRoute,
                                animateHomeCollectionGifs = currentRoute is TabsRoute,
                                libraryDisintegrationRequest = libraryDisintegrationRequests.current,
                                continueWatchingDisintegrationRequest = continueWatchingDisintegrationRequests.current,
                                requestedSettingsPageName = requestedSettingsPageName,
                            )
                        },
                        actions = { isTabletLayout ->
                            AppTabActions(
                                onCatalogClick = onCatalogClick,
                                onPosterClick = navController::openPreview,
                                onPosterLongClick = { meta ->
                                    openPosterActions(PosterActionTarget(preview = meta))
                                },
                                onLibraryPosterClick = { item ->
                                    navController.navigate(
                                        DetailRoute(type = item.type, id = item.id, title = item.name),
                                    )
                                },
                                onLibraryPosterLongClick = { item, section ->
                                    openPosterActions(
                                        PosterActionTarget(
                                            preview = item.toMetaPreview(),
                                            libraryItem = item,
                                            libraryListKey = section.type,
                                        ),
                                    )
                                },
                                onLibrarySectionViewAllClick = onLibrarySectionViewAllClick,
                                onCloudFilePlay = { item, file ->
                                    coroutineScope.launch {
                                        val resumeItem = WatchProgressRepository
                                            .progressForVideo(
                                                videoId = item.playbackVideoId(file),
                                                parentMetaId = item.id,
                                            )
                                            ?.takeIf { it.isResumable }
                                            ?.toContinueWatchingItem()
                                        if (
                                            !launchCloudLibraryFile(
                                                item = item,
                                                file = file,
                                                resumePositionMs = resumeItem?.resumePositionMs,
                                                resumeProgressFraction = resumeItem?.resumeProgressFraction,
                                            )
                                        ) {
                                            OboyToastController.show(cloudLibraryPlayFailedText)
                                        }
                                    }
                                },
                                onConnectCloudClick = {
                                    if (useNativeNavigation && !isTabletLayout) {
                                        activateTab(AppScreenTab.Settings)
                                        navController.navigate(
                                            SettingsPageRoute(
                                                pageName = "Debrid",
                                                title = debridSettingsTitle,
                                            )
                                        )
                                    } else {
                                        requestedSettingsPageName = "Debrid"
                                        activateTab(AppScreenTab.Settings)
                                    }
                                },
                                onSearchClick = {
                                    activateTab(AppScreenTab.Search)
                                    searchFocusRequestCount++
                                },
                                onSearchBack = { activateTab(AppScreenTab.Home) },
                                onMusicSettingsClick = {
                                    if (useNativeNavigation && !isTabletLayout) {
                                        activateTab(AppScreenTab.Settings)
                                        navController.navigate(SettingsPageRoute(pageName = "Music", title = "Music"))
                                    } else {
                                        requestedSettingsPageName = "Music"
                                        activateTab(AppScreenTab.Settings)
                                    }
                                },
                                onLiveTvAddSourceClick = {
                                    if (useNativeNavigation && !isTabletLayout) {
                                        activateTab(AppScreenTab.Settings)
                                        navController.navigate(SettingsPageRoute(pageName = "MediaServers", title = "Sources"))
                                    } else {
                                        requestedSettingsPageName = "MediaServers"
                                        activateTab(AppScreenTab.Settings)
                                    }
                                },
                                onDownloadsClick = { navController.navigate(DownloadsRoute(downloadsTitle)) },
                                onCalendarClick = { navController.navigate(CalendarRoute(calendarTitle)) },
                                onContinueWatchingClick = onContinueWatchingClick,
                                onContinueWatchingLongPress = onContinueWatchingLongPress,
                                onSwitchProfile = onSwitchProfile,
                                onSettingsPageClick = if (useNativeNavigation && !isTabletLayout) {
                                    { pageName, title ->
                                        navController.navigate(SettingsPageRoute(pageName, title))
                                    }
                                } else {
                                    null
                                },
                                onHomescreenSettingsClick = { navController.navigate(HomescreenSettingsRoute(homescreenSettingsTitle)) },
                                onCatalogsSettingsClick = { navController.navigate(CatalogsSettingsRoute(catalogsSettingsTitle)) },
                                onMetaScreenSettingsClick = { navController.navigate(MetaScreenSettingsRoute(metaScreenSettingsTitle)) },
                                onContinueWatchingSettingsClick = { navController.navigate(ContinueWatchingSettingsRoute(continueWatchingSettingsTitle)) },
                                onAddonsSettingsClick = { navController.navigate(AddonsSettingsRoute(addonsSettingsTitle)) },
                                onPluginsSettingsClick = {
                                    if (AppFeaturePolicy.pluginsEnabled) {
                                        navController.navigate(PluginsSettingsRoute(pluginsSettingsTitle))
                                    }
                                },
                                onAccountSettingsClick = { navController.navigate(AccountSettingsRoute(accountSettingsTitle)) },
                                onSupportersContributorsSettingsClick = {
                                    if (AppFeaturePolicy.supportersContributorsPageEnabled) {
                                        navController.navigate(SupportersContributorsSettingsRoute(supportersSettingsTitle))
                                    }
                                },
                                onLicensesAttributionsSettingsClick = {
                                    navController.navigate(LicensesAttributionsSettingsRoute(licensesSettingsTitle))
                                },
                                onCheckForUpdatesClick = if (AppFeaturePolicy.inAppUpdaterEnabled) {
                                    {
                                        appUpdaterController.checkForUpdates(
                                            force = true,
                                            showNoUpdateFeedback = true,
                                        )
                                    }
                                } else {
                                    null
                                },
                                onTestUpdateBannerClick = null,
                                onCollectionsSettingsClick = { navController.navigate(CollectionsRoute(collectionsTitle)) },
                                onWatchPartySettingsClick = { navController.navigate(PartyRoute(title = watchPartyTitle)) },
                                onFolderClick = { collectionId, folderId ->
                                    val folderTitle = CollectionRepository.collections.value
                                        .firstOrNull { it.id == collectionId }
                                        ?.folders
                                        ?.firstOrNull { it.id == folderId }
                                        ?.title
                                        .orEmpty()
                                    navController.navigate(
                                        FolderDetailRoute(
                                            collectionId = collectionId,
                                            folderId = folderId,
                                            title = folderTitle.ifBlank { collectionsTitle },
                                        )
                                    )
                                },
                                onRequestedSettingsPageConsumed = {
                                    requestedSettingsPageName = null
                                },
                                onInitialHomeContentRendered = { initialHomeReady = true },
                            )
                        },
                        onBack = {
                            if (selectedTab != AppScreenTab.Home) {
                                activateTab(AppScreenTab.Home)
                            } else {
                                showExitConfirmation = !showExitConfirmation
                            }
                        },
                        onTabSelected = ::handleRootTabClick,
                        onProfileSelected = { profile ->
                            if (profile.profileIndex != ProfileRepository.state.value.activeProfile?.profileIndex) {
                                profileSwitchLoading = true
                                NativeTabBridge.publishTabBarVisible(false)
                                activateTab(AppScreenTab.Home)
                                ProfileRepository.selectProfile(profile.profileIndex)
                                SyncManager.pullAllForProfile(profile.profileIndex)
                            }
                        },
                        onAddProfileRequested = onSwitchProfile,
                    )
                }
                entry<DetailRoute> { route ->
                    DetailsDestination(
                        route = route,
                        navController = navController,
                        onPlay = onPlay,
                        onPlayManually = onPlayManually,
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = LocalNavAnimatedContentScope.current,
                    )
                }
                entry<PersonDetailRoute> { route ->
                    PersonDestination(
                        route = route,
                        navController = navController,
                        sharedTransitionScope = this@SharedTransitionLayout,
                        animatedVisibilityScope = LocalNavAnimatedContentScope.current,
                    )
                }
                entry<EntityBrowseRoute> { route ->
                    EntityDestination(route = route, navController = navController)
                }
                entry<StreamRoute> { route ->
                    StreamDestination(
                        route = route,
                        onLandscapeLoadingChanged = { visible ->
                            if (currentRoute == route) streamLandscapeLoadingVisible = visible
                        },
                        navController = navController,
                        p2pEnabled = p2pSettingsUiState.p2pEnabled,
                        openExternalPlayback = ::openExternalPlayback,
                        openExternalStreamUrl = ::openExternalStreamUrl,
                    )
                }
                entry<PlayerRoute>(
                    metadata = if (isIos) {
                        NavDisplay.transitionSpec {
                            fadeIn(animationSpec = tween(220)) togetherWith
                                fadeOut(animationSpec = tween(220))
                        } + NavDisplay.popTransitionSpec {
                            fadeIn(animationSpec = tween(220)) togetherWith
                                fadeOut(animationSpec = tween(220))
                        }
                    } else {
                        emptyMap()
                    },
                ) { route ->
                    if (!isIos) {
                        DisposableEffect(route) {
                            visiblePlayerEntries += 1
                            onDispose { visiblePlayerEntries -= 1 }
                        }
                    }
                    PlayerDestination(
                        route = route,
                        navController = navController,
                        externalPlayerId = playerSettingsUiState.externalPlayerId,
                        externalPlayerNotConfiguredText = externalPlayerNotConfiguredText,
                        externalPlayerFailedText = externalPlayerFailedText,
                        onExternalPlayerLaunch = { launch, contentEndSeconds ->
                            lastExternalPlayerLaunch = launch
                            lastExternalContentEndSeconds = contentEndSeconds
                        },
                        launchExternalPlayer = launchExternalPlayer,
                        openExternalStreamUrl = ::openExternalStreamUrl,
                        onOpenPartyMedia = ::openPartyMedia,
                    )
                }
                entry<CatalogRoute> { route ->
                    CatalogDestination(
                        route = route,
                        navController = navController,
                        onPosterLongClick = openPosterActions,
                    )
                }
                entry<HomescreenSettingsRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        HomescreenSettingsScreen(onBack = onBack)
                    }
                }
                entry<CatalogsSettingsRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        CatalogsSettingsScreen(onBack = onBack)
                    }
                }
                entry<MetaScreenSettingsRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        MetaScreenSettingsScreen(onBack = onBack)
                    }
                }
                entry<ContinueWatchingSettingsRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        ContinueWatchingSettingsScreen(onBack = onBack)
                    }
                }
                entry<SettingsPageRoute> { route ->
                    SettingsRootDestination(
                        route = route,
                        navController = navController,
                        useNativeNavigation = useNativeNavigation,
                        collectionsTitle = collectionsTitle,
                        onCheckForUpdates = if (AppFeaturePolicy.inAppUpdaterEnabled) {
                            { appUpdaterController.checkForUpdates(force = true, showNoUpdateFeedback = true) }
                        } else null,
                        onTestUpdateBanner = null,
                    )
                }
                entry<DownloadsRoute> { route ->
                    DownloadsDestination(
                        route = route,
                        navController = navController,
                        useNativeNavigation = useNativeNavigation,
                        onOpenDownload = ::openDownloadedItem,
                    )
                }
                entry<CalendarRoute> { route ->
                    CalendarDestination(route = route, navController = navController)
                }
                entry<DownloadShowRoute> { route ->
                    DownloadShowDestination(
                        route = route,
                        navController = navController,
                        onOpenDownload = ::openDownloadedItem,
                    )
                }
                entry<AddonsSettingsRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        AddonsSettingsScreen(onBack = onBack)
                    }
                }
                if (AppFeaturePolicy.pluginsEnabled) {
                    entry<PluginsSettingsRoute> { route ->
                        SettingsDestination(route, navController) { onBack ->
                            PluginsSettingsScreen(onBack = onBack)
                        }
                    }
                }
                entry<PartyRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        PartyScreen(
                            initialCode = route.code,
                            onBack = onBack,
                            onWatch = ::openPartyMedia,
                        )
                    }
                }
                entry<AccountSettingsRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        AccountSettingsScreen(onBack = onBack)
                    }
                }
                entry<SupportersContributorsSettingsRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        if (AppFeaturePolicy.supportersContributorsPageEnabled) {
                            SupportersContributorsSettingsScreen(onBack = onBack)
                        } else {
                            LaunchedEffect(Unit) { onBack() }
                        }
                    }
                }
                entry<LicensesAttributionsSettingsRoute> { route ->
                    SettingsDestination(route, navController) { onBack ->
                        LicensesAttributionsSettingsScreen(onBack = onBack)
                    }
                }
                entry<CollectionsRoute> { route ->
                    CollectionsDestination(
                        route = route,
                        navController = navController,
                        newCollectionTitle = newCollectionTitle,
                    )
                }
                entry<CollectionEditorRoute> { route ->
                    CollectionEditorDestination(
                        route = route,
                        navController = navController,
                        useNativeNavigation = useNativeNavigation,
                    )
                }
                entry<CollectionEditorPageRoute> { route ->
                    CollectionEditorPageDestination(
                        route = route,
                        navController = navController,
                    )
                }
                entry<FolderDetailRoute> { route ->
                    FolderDestination(
                        route = route,
                        navController = navController,
                        onCatalogClick = onCatalogClick,
                        onPosterLongClick = openPosterActions,
                    )
                }
                    }.let { provider ->
                        { key ->
                            routeDisposalDecorator.register(
                                key = key,
                                entry = if (posterNavigationEnabled) {
                                    posterNavigationEntry(key, provider(key), posterNavigation)
                                } else {
                                    provider(key)
                                },
                            )
                        }
                    },
                )
                }
            }
            }

            selectedPosterActionTarget?.let { posterActionTarget ->
                key(posterActionTarget) {
                    val preview = posterActionTarget.preview
                    val isSaved = LibraryRepository.isSaved(preview.id, preview.type)
                    val isWatched = WatchingState.isPosterWatched(
                        watchedKeys = watchedUiState.watchedKeys,
                        item = preview,
                        fullyWatchedSeriesKeys = fullyWatchedSeriesKeys,
                    )
                    val removesFromLibrary = isSaved
                    val libraryItem = posterActionTarget.libraryItem
                        ?: preview.toLibraryItem(savedAtEpochMs = 0L)
                    OboyPosterZoomActionOverlay(
                        imageUrl = selectedPosterAnchor?.imageUrl ?: preview.poster,
                        title = preview.name,
                        subtitle = preview.releaseInfo
                            ?.takeIf { it.isNotBlank() }
                            ?.let { formatReleaseDateForDisplay(it) }
                            ?: preview.type.replaceFirstChar { char ->
                                if (char.isLowerCase()) char.titlecase() else char.toString()
                            },
                        isWatched = isWatched,
                        isInLibrary = posterActionTarget.libraryItem == null &&
                            libraryMembershipLookup.contains(preview.id, preview.type),
                        anchor = selectedPosterAnchor,
                        actions = listOf(
                            PosterZoomOverlayAction(
                                icon = if (isSaved) Icons.Default.DeleteOutline else Icons.Default.Add,
                                label = if (isSaved) {
                                    stringResource(Res.string.hero_remove_from_library)
                                } else {
                                    stringResource(Res.string.hero_add_to_library)
                                },
                                isDestructive = removesFromLibrary,
                                exitAnimation = if (removesFromLibrary && !isRemoteLibrarySource) {
                                    PosterZoomOverlayExitAnimation.DISINTEGRATE
                                } else {
                                    PosterZoomOverlayExitAnimation.COLLAPSE
                                },
                                onSelected = {
                                    if (posterActionTarget.libraryItem != null) {
                                        val animationKey = posterActionTarget.libraryListKey
                                            ?.let { listKey -> librarySectionItemKey(listKey, libraryItem) }
                                        if (isRemoteLibrarySource) {
                                            coroutineScope.launch {
                                                val listKey = posterActionTarget.libraryListKey
                                                val removeMembership: suspend (Set<TrackingProviderId>) ->
                                                    TrackingMembershipApplyResult = { confirmedProviders ->
                                                    if (listKey.isNullOrBlank()) {
                                                        val currentMembership = LibraryRepository.getMembershipSnapshot(libraryItem)
                                                        LibraryRepository.applyMembershipChanges(
                                                            item = libraryItem,
                                                            desiredMembership = currentMembership.mapValues { false },
                                                            confirmedRemovalProviders = confirmedProviders,
                                                        )
                                                    } else {
                                                        LibraryRepository.removeFromList(
                                                            item = libraryItem,
                                                            listKey = listKey,
                                                            confirmedRemovalProviders = confirmedProviders,
                                                        )
                                                    }
                                                }
                                                val removeMembershipWithAnimation:
                                                    suspend (Set<TrackingProviderId>) -> TrackingMembershipApplyResult =
                                                    { confirmedProviders ->
                                                        val request = if (removesFromLibrary) {
                                                            animationKey?.let(libraryDisintegrationRequests::arm)
                                                        } else {
                                                            null
                                                        }
                                                        try {
                                                            removeMembership(confirmedProviders).also { result ->
                                                                if (result.requiresRemovalConfirmation && request != null) {
                                                                    libraryDisintegrationRequests.cancel(request)
                                                                }
                                                            }
                                                        } catch (error: Throwable) {
                                                            request?.let(libraryDisintegrationRequests::cancel)
                                                            throw error
                                                        }
                                                    }
                                                executeTrackingMembershipOperation(
                                                    operation = { removeMembershipWithAnimation(emptySet()) },
                                                    onSuccess = { result ->
                                                        if (result.requiresRemovalConfirmation) {
                                                            pendingTrackingRemoval = PendingTrackingMembershipRemoval(
                                                                itemTitle = libraryItem.name,
                                                                confirmations = result.requiredRemovalConfirmations,
                                                                retry = removeMembershipWithAnimation,
                                                                onApplied = {},
                                                                onFailure = { error ->
                                                                    OboyToastController.show(
                                                                        error.message
                                                                            ?: trackingListsUpdateFailedMessage,
                                                                    )
                                                                },
                                                            )
                                                        }
                                                    },
                                                    onFailure = { error ->
                                                        OboyToastController.show(
                                                            error.message ?: trackingListsUpdateFailedMessage,
                                                        )
                                                    },
                                                )
                                            }
                                        } else {
                                            if (removesFromLibrary) {
                                                animationKey?.let(libraryDisintegrationRequests::arm)
                                            }
                                            LibraryRepository.remove(libraryItem.id)
                                        }
                                    } else {
                                        coroutineScope.launch {
                                            toggleLibraryWithFeedback(
                                                item = libraryItem,
                                                failureMessage = trackingListsUpdateFailedMessage,
                                                onRemovalConfirmation = { pending -> pendingTrackingRemoval = pending },
                                            )
                                        }
                                    }
                                },
                            ),
                            PosterZoomOverlayAction(
                                icon = Icons.AutoMirrored.Filled.PlaylistAdd,
                                label = stringResource(Res.string.library_manage_lists),
                                onSelected = {
                                    pickerItem = libraryItem
                                    pickerTitle = preview.name
                                    pickerTabs = LibraryRepository.libraryListTabs(libraryItem)
                                    pickerMembership = pickerTabs.associate { it.key to false }
                                    pickerPending = true
                                    pickerError = null
                                    showLibraryListPicker = true
                                    coroutineScope.launch {
                                        runCatching {
                                            val snapshot = LibraryRepository.getMembershipSnapshot(libraryItem)
                                            val tabs = LibraryRepository.libraryListTabs(libraryItem)
                                            pickerTabs = tabs
                                            pickerMembership = tabs.associate { tab ->
                                                tab.key to (snapshot[tab.key] == true)
                                            }
                                        }.onFailure { error ->
                                            pickerError = error.message ?: getString(Res.string.trakt_lists_load_failed)
                                        }
                                        pickerPending = false
                                    }
                                },
                            ),
                            PosterZoomOverlayAction(
                                icon = if (isWatched) Icons.Default.CheckCircle else Icons.Default.CheckCircleOutline,
                                label = if (isWatched) {
                                    stringResource(Res.string.hero_mark_unwatched)
                                } else {
                                    stringResource(Res.string.hero_mark_watched)
                                },
                                onSelected = {
                                    coroutineScope.launch {
                                        WatchingActions.togglePosterWatched(preview)
                                    }
                                },
                            ),
                        ),
                        hazeState = posterOverlayHazeState,
                        onDismissed = {
                            selectedPosterActionTarget = null
                            selectedPosterAnchor = null
                        },
                    )
                }
            }

            selectedContinueWatchingForActions?.let { item ->
                selectedContinueWatchingZoomAnchor?.let { anchor ->
                    key(item.videoId, anchor) {
                        val showManualPlayOption = streamAutoPlayEnabled && canSelectContinueWatchingStreams(item)
                        val showDetailsOption = !item.isCloudLibraryContinueWatchingItem()
                        OboyPosterZoomActionOverlay(
                            imageUrl = cloudLibraryDisplayArtworkUrl(anchor.imageUrl ?: item.poster ?: item.imageUrl),
                            title = item.title,
                            subtitle = localizedContinueWatchingSubtitle(item),
                            blurred = item.shouldBlurContinueWatchingArtwork(
                                blurUnwatchedEpisodes = continueWatchingPreferencesUiState.blurNextUp,
                                useEpisodeThumbnails = continueWatchingPreferencesUiState.useEpisodeThumbnails,
                                artworkUrl = anchor.imageUrl ?: item.poster ?: item.imageUrl,
                            ),
                            depthSurface = OboyCardDepthSurface.ContinueWatching,
                            anchor = anchor,
                            actions = buildList {
                                if (showDetailsOption) {
                                    add(
                                        PosterZoomOverlayAction(
                                            icon = Icons.Default.Info,
                                            label = stringResource(Res.string.cw_action_go_to_details),
                                            onSelected = {
                                                navController.navigate(item.toContinueWatchingDetailRoute())
                                            },
                                        ),
                                    )
                                }
                                if (showManualPlayOption) {
                                    add(
                                        PosterZoomOverlayAction(
                                            icon = Icons.Default.PlayArrow,
                                            label = stringResource(Res.string.play_manually),
                                            onSelected = { onContinueWatchingPlayManually(item) },
                                        ),
                                    )
                                }
                                if (!item.isNextUp && canPlayContinueWatching(item)) {
                                    add(
                                        PosterZoomOverlayAction(
                                            icon = Icons.Default.Replay,
                                            label = stringResource(Res.string.cw_action_start_from_beginning),
                                            onSelected = { onContinueWatchingStartFromBeginning(item) },
                                        ),
                                    )
                                }
                                if (item.canMarkWatched()) {
                                    add(
                                        PosterZoomOverlayAction(
                                            icon = Icons.Default.CheckCircle,
                                            label = stringResource(Res.string.hero_mark_watched),
                                            onSelected = { onContinueWatchingMarkWatched(item) },
                                        ),
                                    )
                                }
                                add(
                                    PosterZoomOverlayAction(
                                        icon = Icons.Default.DeleteOutline,
                                        label = stringResource(Res.string.cw_action_remove),
                                        isDestructive = true,
                                        onSelected = { onContinueWatchingRemove(item) },
                                    ),
                                )
                            },
                            hazeState = posterOverlayHazeState,
                            onDismissed = {
                                selectedContinueWatchingForActions = null
                                selectedContinueWatchingZoomAnchor = null
                            },
                        )
                    }
                }
            }

            OboyContinueWatchingActionSheet(
                item = selectedContinueWatchingForActions.takeIf { selectedContinueWatchingZoomAnchor == null },
                showManualPlayOption = streamAutoPlayEnabled &&
                    selectedContinueWatchingForActions?.let(::canSelectContinueWatchingStreams) == true,
                showDetailsOption = selectedContinueWatchingForActions?.isCloudLibraryContinueWatchingItem() != true,
                onDismiss = { selectedContinueWatchingForActions = null },
                onOpenDetails = {
                    selectedContinueWatchingForActions?.let { item ->
                        navController.navigate(item.toContinueWatchingDetailRoute())
                    }
                },
                onStartFromBeginning = selectedContinueWatchingForActions
                    ?.takeIf { !it.isNextUp && canPlayContinueWatching(it) }
                    ?.let { item -> { onContinueWatchingStartFromBeginning(item) } },
                onPlayManually = selectedContinueWatchingForActions
                    ?.let { item -> { onContinueWatchingPlayManually(item) } },
                onMarkWatched = selectedContinueWatchingForActions
                    ?.takeIf { it.canMarkWatched() }
                    ?.let { item -> { onContinueWatchingMarkWatched(item) } },
                onRemove = {
                    selectedContinueWatchingForActions?.let(onContinueWatchingRemove)
                },
            )

            TrackingListPickerDialog(
                visible = showLibraryListPicker,
                preferredProviderId = librarySourceMode.providerId,
                title = pickerTitle,
                tabs = pickerTabs,
                membership = pickerMembership,
                isPending = pickerPending,
                errorMessage = pickerError,
                onToggle = { listKey ->
                    pickerMembership = toggleTrackingLibraryMembership(
                        tabs = pickerTabs,
                        membership = pickerMembership,
                        key = listKey,
                    )
                },
                onDismiss = {
                    if (!pickerPending) {
                        showLibraryListPicker = false
                        pickerItem = null
                        pickerError = null
                    }
                },
                onSave = {
                    val item = pickerItem ?: return@TrackingListPickerDialog
                    coroutineScope.launch {
                        pickerPending = true
                        pickerError = null
                        val desiredMembership = pickerMembership.toMap()
                        val applyMembership: suspend (Set<TrackingProviderId>) ->
                            TrackingMembershipApplyResult = { confirmedProviders ->
                            LibraryRepository.applyMembershipChanges(
                                item = item,
                                desiredMembership = desiredMembership,
                                confirmedRemovalProviders = confirmedProviders,
                            )
                        }
                        val completeMembershipUpdate: suspend (TrackingMembershipApplyResult) -> Unit = { result ->
                            showTrackingMembershipRewriteFeedback(result)
                            showLibraryListPicker = false
                            pickerItem = null
                            pickerError = null
                        }
                        executeTrackingMembershipOperation(
                            operation = { applyMembership(emptySet()) },
                            onSuccess = { result ->
                                if (result.requiresRemovalConfirmation) {
                                    pendingTrackingRemoval = PendingTrackingMembershipRemoval(
                                        itemTitle = item.name,
                                        confirmations = result.requiredRemovalConfirmations,
                                        retry = applyMembership,
                                        onApplied = completeMembershipUpdate,
                                        onFailure = { error ->
                                            pickerError = error.message ?: trackingListsUpdateFailedMessage
                                        },
                                    )
                                } else {
                                    completeMembershipUpdate(result)
                                }
                            },
                            onFailure = { error ->
                                pickerError = error.message ?: trackingListsUpdateFailedMessage
                            },
                        )
                        pickerPending = false
                    }
                },
            )

            TrackingMembershipRemovalConfirmationHost(
                pending = pendingTrackingRemoval,
                onPendingChange = { pendingTrackingRemoval = it },
            )

            OboyStatusModal(
                title = stringResource(Res.string.app_exit_title),
                message = stringResource(Res.string.app_exit_message),
                isVisible = showExitConfirmation,
                confirmText = stringResource(Res.string.action_yes),
                dismissText = stringResource(Res.string.action_no),
                onConfirm = {
                    showExitConfirmation = false
                    platformExitApp()
                },
                onDismiss = {
                    showExitConfirmation = false
                },
            )

            if (profileSwitchLoading) {
                LaunchedEffect(Unit) {
                    kotlinx.coroutines.delay(1200)
                    profileSwitchLoading = false
                }
            }

            OboyFloatingPrompt(
                // On a TV it would cover the highlighted item, and Continue watching is on Home anyway.
                visible = resumePromptItem != null && !tv.oboy.app.core.tv.DeviceMode.isTv,
                imageUrl = resumePromptItem?.poster ?: resumePromptItem?.imageUrl,
                title = resumePromptItem?.title.orEmpty(),
                subtitle = resumePromptItem?.let { localizedContinueWatchingSubtitle(it) }.orEmpty(),
                progressFraction = resumePromptItem?.progressFraction ?: 0f,
                actionLabel = stringResource(Res.string.resume_prompt_action),
                onAction = {
                    val item = resumePromptItem ?: return@OboyFloatingPrompt
                    resumePromptItem = null
                    openContinueWatching(item, false, false)
                },
                onDismiss = { resumePromptItem = null },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .zIndex(15f),
            )

            Box(Modifier.fillMaxSize().zIndex(12f)) {
                tv.oboy.app.features.sports.SportsOverlayHost()
                tv.oboy.app.features.iptv.TvGuideHost()
                tv.oboy.app.features.music.MusicPlayerHost()
            }

            OboyToastHost(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .zIndex(20f),
            )

            }
        }
}

private fun AppRoute?.drawsUnderVerticalBar(selectedTab: AppScreenTab): Boolean =
    when (this) {
        is DetailRoute, is StreamRoute, is PlayerRoute -> true
        is TabsRoute -> selectedTab == AppScreenTab.Home || selectedTab == AppScreenTab.Library
        else -> false
    }

internal fun ContinueWatchingItem.toContinueWatchingDetailRoute(): DetailRoute =
    DetailRoute(
        type = parentMetaType,
        id = parentMetaId,
        title = title,
        episodeFocus = if (isNextUp) DetailEpisodeFocus(videoId, seasonNumber, episodeNumber) else null,
    )
