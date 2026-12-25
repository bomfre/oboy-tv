package tv.oboy.app.features.settings

import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import tv.oboy.app.core.tv.tvLeftOpens
import tv.oboy.app.core.tv.tvSidePaneEntry
import tv.oboy.app.core.tv.tvSidePane
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import tv.oboy.app.core.tv.TvFocusKeeper
import tv.oboy.app.core.tv.TvSidePane
import tv.oboy.app.core.tv.DeviceMode
import tv.oboy.app.core.build.AppFeaturePolicy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tv.oboy.app.core.ui.LocalScreenActive
import tv.oboy.app.core.ui.ScreenActivityEffect
import tv.oboy.app.core.ui.AppTheme
import tv.oboy.app.core.ui.LocalOboyBottomNavigationOverlayPadding
import tv.oboy.app.core.ui.OboyReorderableLazyColumn
import tv.oboy.app.core.ui.OboyScreen
import tv.oboy.app.core.ui.OboyScreenHeader
import tv.oboy.app.core.ui.PlatformBackHandler
import tv.oboy.app.core.ui.isLiquidGlassNativeTabBarSupported
import tv.oboy.app.features.addons.AddonListRow
import tv.oboy.app.features.addons.AddonRepository
import tv.oboy.app.features.details.MetaScreenSettingsRepository
import tv.oboy.app.features.details.MetaScreenSettingsUiState
import tv.oboy.app.core.ui.PosterCardStyleRepository
import tv.oboy.app.core.ui.PosterCardStyleUiState
import tv.oboy.app.features.collection.CollectionRepository
import tv.oboy.app.features.addons.enabledAddons
import tv.oboy.app.features.addons.firstEnabledManifestError
import tv.oboy.app.features.addons.hasPendingEnabledManifests
import tv.oboy.app.features.addons.isWaitingForFirstEnabledManifest
import tv.oboy.app.features.addons.rememberAddonListRows
import tv.oboy.app.features.debrid.DebridSettings
import tv.oboy.app.features.debrid.DebridSettingsRepository
import tv.oboy.app.features.home.HomeCatalogSettingsItem
import tv.oboy.app.features.home.HomeCatalogSettingsRepository
import tv.oboy.app.features.home.buildAddonCatalogRefreshSignature
import tv.oboy.app.features.mdblist.MdbListSettings
import tv.oboy.app.features.mdblist.MdbListSettingsRepository
import tv.oboy.app.features.mdblist.MdbListTracker
import tv.oboy.app.features.notifications.EpisodeReleaseNotificationsRepository
import tv.oboy.app.features.notifications.EpisodeReleaseNotificationsUiState

import tv.oboy.app.features.profiles.ProfileRepository
import tv.oboy.app.features.simkl.SimklAuthRepository
import tv.oboy.app.features.simkl.SimklAuthUiState
import tv.oboy.app.features.trakt.TraktAuthUiState
import tv.oboy.app.features.trakt.TraktAuthRepository
import tv.oboy.app.features.trakt.TraktCommentsSettings
import tv.oboy.app.features.tracking.TrackingSettingsRepository
import tv.oboy.app.features.tracking.TrackingSettingsUiState
import tv.oboy.app.features.tmdb.TmdbSettings
import tv.oboy.app.features.tmdb.TmdbSettingsRepository
import tv.oboy.app.features.usenet.UsenetRepository
import tv.oboy.app.features.watchprogress.ContinueWatchingPreferencesRepository
import tv.oboy.app.features.watchprogress.ContinueWatchingPreferencesUiState
import tv.oboy.app.navigation.LocalUseNativeNavigation
import tv.oboy.app.features.party.PartyRepository
import tv.oboy.app.features.p2p.P2pSettingsRepository
import tv.oboy.app.isIos
import oboy.composeapp.generated.resources.Res
import oboy.composeapp.generated.resources.compose_settings_page_root
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private val SettingsSearchRevealThreshold = 28.dp
private const val SettingsSearchRevealAnimationMillis = 240L
private const val SettingsSearchRevealHapticDelayMillis = 90L

@Composable
private fun watchPartyRow(onClick: () -> Unit): (() -> Unit)? {
    val available by PartyRepository.available.collectAsStateWithLifecycle()
    return onClick.takeIf { available }
}

private fun SettingsPage.isEnabledByPolicy(): Boolean =
    when (this) {
        SettingsPage.SupportersContributors -> AppFeaturePolicy.supportersContributorsPageEnabled
        SettingsPage.PlaybackP2p -> P2pSettingsRepository.isVisible
        SettingsPage.Usenet, SettingsPage.UsenetSorting, SettingsPage.UsenetDiagnostics, SettingsPage.UsenetStats ->
            UsenetRepository.isSupported
        SettingsPage.PlaybackBuffer -> !isIos
        else -> true
    }

@Composable
private fun settingsPageTitles(): Map<SettingsPage, String> {
    val titles = mutableMapOf<SettingsPage, String>()
    for (page in SettingsPage.entries) {
        titles[page] = stringResource(page.titleRes)
    }
    return titles
}

@Composable
fun SettingsScreen(
    modifier: Modifier = Modifier,
    rootActionRequests: Flow<Unit> = emptyFlow(),
    initialPageName: String = SettingsPage.Root.name,
    requestedPageName: String? = null,
    onRequestedPageConsumed: () -> Unit = {},
    rootActionsEnabled: Boolean = true,
    isSelectedTab: Boolean = true,
    onNavigatePage: ((pageName: String, title: String) -> Unit)? = null,
    onExternalBack: (() -> Unit)? = null,
    showInternalHeader: Boolean = true,
    onSwitchProfile: (() -> Unit)? = null,
    onHomescreenClick: () -> Unit = {},
    onCatalogsClick: () -> Unit = {},
    onMetaScreenClick: () -> Unit = {},
    onContinueWatchingClick: () -> Unit = {},
    onAddonsClick: () -> Unit = {},
    onPluginsClick: () -> Unit = {},
    onAccountClick: () -> Unit = {},
    onSupportersContributorsClick: () -> Unit = {},
    onLicensesAttributionsClick: () -> Unit = {},
    onCheckForUpdatesClick: (() -> Unit)? = null,
    onTestUpdateBannerClick: (() -> Unit)? = null,
    onCollectionsClick: () -> Unit = {},
    onWatchPartyClick: () -> Unit = {},
) {
    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
    ) {
        val screenActive = LocalScreenActive.current
        val pageStateHolder = rememberSaveableStateHolder()

        val selectedTheme by remember {
            ThemeSettingsRepository.ensureLoaded()
            ThemeSettingsRepository.selectedTheme
        }.collectAsStateWithLifecycle()
        val amoledEnabled by remember { ThemeSettingsRepository.amoledEnabled }.collectAsStateWithLifecycle()
        val useNativeNavigation = LocalUseNativeNavigation.current
        val liquidGlassNativeTabBarSupported = remember(useNativeNavigation) {
            !useNativeNavigation && isLiquidGlassNativeTabBarSupported()
        }
        val selectedAppLanguage by remember { ThemeSettingsRepository.selectedAppLanguage }.collectAsStateWithLifecycle()
        val appIconState by remember {
            AppIconRepository.ensureLoaded()
            AppIconRepository.state
        }.collectAsStateWithLifecycle()
        val appIconScope = rememberCoroutineScope()
        val onAppIconSelected: (AppIconOption) -> Unit = { icon ->
            appIconScope.launch { AppIconRepository.select(icon) }
        }
        val tmdbSettings by remember {
            TmdbSettingsRepository.ensureLoaded()
            TmdbSettingsRepository.uiState
        }.collectAsStateWithLifecycle()
        val mdbListSettings by remember {
            MdbListSettingsRepository.ensureLoaded()
            MdbListSettingsRepository.uiState
        }.collectAsStateWithLifecycle()
        val debridSettings by remember {
            DebridSettingsRepository.ensureLoaded()
            DebridSettingsRepository.uiState
        }.collectAsStateWithLifecycle()
        val traktAuthUiState by remember {
            TraktAuthRepository.ensureLoaded()
            TraktAuthRepository.uiState
        }.collectAsStateWithLifecycle()
        val simklAuthUiState by remember {
            SimklAuthRepository.ensureLoaded()
            SimklAuthRepository.uiState
        }.collectAsStateWithLifecycle()
        val traktCommentsEnabled by remember {
            TraktCommentsSettings.ensureLoaded()
            TraktCommentsSettings.enabled
        }.collectAsStateWithLifecycle()
        val mdbListConnected by remember {
            MdbListTracker.ensureLoaded()
            MdbListTracker.isAuthenticated
        }.collectAsStateWithLifecycle()
        val trackingSettingsUiState by remember {
            TrackingSettingsRepository.ensureLoaded()
            TrackingSettingsRepository.uiState
        }.collectAsStateWithLifecycle()
        val addonsUiState by remember {
            AddonRepository.initialize()
            AddonRepository.uiState
        }.collectAsStateWithLifecycle()
        val homescreenCatalogRefreshKey = remember(addonsUiState.addons) {
            buildAddonCatalogRefreshSignature(addonsUiState.addons)
        }
        val addonManifestsLoading = addonsUiState.addons.hasPendingEnabledManifests()
        val addonManifestErrorMessage = addonsUiState.addons.firstEnabledManifestError()
        val homescreenSettingsUiState by remember {
            HomeCatalogSettingsRepository.snapshot()
            HomeCatalogSettingsRepository.uiState
        }.collectAsStateWithLifecycle()
        val collections by CollectionRepository.collections.collectAsStateWithLifecycle()
        val addonListRows = rememberAddonListRows()
        val metaScreenSettingsUiState by remember {
            MetaScreenSettingsRepository.ensureLoaded()
            MetaScreenSettingsRepository.uiState
        }.collectAsStateWithLifecycle()
        val continueWatchingPreferencesUiState by remember {
            ContinueWatchingPreferencesRepository.ensureLoaded()
            ContinueWatchingPreferencesRepository.uiState
        }.collectAsStateWithLifecycle()
        val posterCardStyleUiState by remember {
            PosterCardStyleRepository.ensureLoaded()
            PosterCardStyleRepository.uiState
        }.collectAsStateWithLifecycle()
        val episodeReleaseNotificationsUiState by remember {
            EpisodeReleaseNotificationsRepository.ensureLoaded()
            EpisodeReleaseNotificationsRepository.uiState
        }.collectAsStateWithLifecycle()
        val profileSettingsState by remember {
            ProfileRepository.state
        }.collectAsStateWithLifecycle()

        LaunchedEffect(homescreenCatalogRefreshKey) {
            val enabledAddons = addonsUiState.addons.enabledAddons()
            if (!enabledAddons.isWaitingForFirstEnabledManifest()) {
                HomeCatalogSettingsRepository.syncCatalogs(enabledAddons)
            }
        }

        LaunchedEffect(Unit) {
            CollectionRepository.initialize()
        }

        LaunchedEffect(collections) {
            HomeCatalogSettingsRepository.syncCollections(collections)
        }

        val initialPage = remember(initialPageName) {
            runCatching { SettingsPage.valueOf(initialPageName) }
                .getOrDefault(SettingsPage.Root)
                .takeIf { it.isEnabledByPolicy() }
                ?: SettingsPage.Root
        }
        var currentPage by rememberSaveable(initialPageName) { mutableStateOf(initialPage.name) }
        val scrollToTopRequests = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
        val pageTitles = if (onNavigatePage != null) settingsPageTitles() else emptyMap()
        val page = remember(currentPage) {
            runCatching { SettingsPage.valueOf(currentPage) }
                .getOrDefault(SettingsPage.Root)
                .takeIf { it.isEnabledByPolicy() }
                ?: SettingsPage.Root
        }
        val previousPage = page.previousPage()

        fun openPage(targetPage: SettingsPage) {
            if (!targetPage.isEnabledByPolicy()) return
            val externalNavigator = onNavigatePage
            if (externalNavigator == null) {
                currentPage = targetPage.name
                return
            }
            if (targetPage == SettingsPage.Root && onExternalBack != null) {
                onExternalBack()
                return
            }
            externalNavigator(
                targetPage.name,
                pageTitles.getValue(targetPage),
            )
        }

        fun navigateBack() {
            val parentPage = previousPage ?: return
            if (onNavigatePage != null && onExternalBack != null) {
                onExternalBack()
            } else {
                currentPage = parentPage.name
            }
        }

        val openHomescreen = if (onNavigatePage != null) {
            { openPage(SettingsPage.Homescreen) }
        } else {
            onHomescreenClick
        }
        val openCatalogs = if (onNavigatePage != null) {
            { openPage(SettingsPage.Catalogs) }
        } else {
            onCatalogsClick
        }
        val openMetaScreen = if (onNavigatePage != null) {
            { openPage(SettingsPage.MetaScreen) }
        } else {
            onMetaScreenClick
        }
        val openContinueWatching = if (onNavigatePage != null) {
            { openPage(SettingsPage.ContinueWatching) }
        } else {
            onContinueWatchingClick
        }
        val openAddons = if (onNavigatePage != null) {
            { openPage(SettingsPage.Addons) }
        } else {
            onAddonsClick
        }
        val openPlugins = if (onNavigatePage != null) {
            { openPage(SettingsPage.Plugins) }
        } else {
            onPluginsClick
        }
        val openAccount = if (onNavigatePage != null) {
            { openPage(SettingsPage.Account) }
        } else {
            onAccountClick
        }
        val openSupportersContributors = if (onNavigatePage != null) {
            { openPage(SettingsPage.SupportersContributors) }
        } else {
            onSupportersContributorsClick
        }
        val openLicensesAttributions = if (onNavigatePage != null) {
            { openPage(SettingsPage.LicensesAttributions) }
        } else {
            onLicensesAttributionsClick
        }

        LaunchedEffect(page, currentPage) {
            if (page.name != currentPage) {
                currentPage = page.name
            }
        }

        ScreenActivityEffect(rootActionRequests, rootActionsEnabled, page) { active ->
            if (!active || !rootActionsEnabled) return@ScreenActivityEffect
            rootActionRequests.collect {
                val pageToOpen = page.previousPage()
                if (pageToOpen != null) {
                    navigateBack()
                } else {
                    scrollToTopRequests.tryEmit(Unit)
                }
            }
        }

        ScreenActivityEffect(requestedPageName, rootActionsEnabled) { active ->
            if (!active || !rootActionsEnabled) return@ScreenActivityEffect
            val requestedPage = requestedPageName ?: return@ScreenActivityEffect
            val targetPage = runCatching { SettingsPage.valueOf(requestedPage) }.getOrNull()
            if (targetPage == null || !targetPage.isEnabledByPolicy()) {
                onRequestedPageConsumed()
                return@ScreenActivityEffect
            }
            openPage(targetPage)
            onRequestedPageConsumed()
        }

        PlatformBackHandler(
            enabled = screenActive && previousPage != null && (rootActionsEnabled || onExternalBack != null),
            onBack = ::navigateBack,
        )

        if (isSelectedTab || page == SettingsPage.Root) {
            pageStateHolder.SaveableStateProvider("content") {
                if (maxWidth >= 768.dp) {
                    TabletSettingsScreen(
                        page = page,
                        scrollToTopRequests = scrollToTopRequests,
                        onPageChange = ::openPage,
                        onNavigateBack = ::navigateBack,
                        showInternalHeader = showInternalHeader,
                        rememberLastProfileEnabled = profileSettingsState.rememberLastProfileEnabled,
                        selectedTheme = selectedTheme,
                        onThemeSelected = ThemeSettingsRepository::setTheme,
                        amoledEnabled = amoledEnabled,
                        onAmoledToggle = ThemeSettingsRepository::setAmoled,
                        liquidGlassNativeTabBarSupported = liquidGlassNativeTabBarSupported,
                        appIconState = appIconState,
                        onAppIconSelected = onAppIconSelected,
                        onAppIconFailureDismissed = AppIconRepository::clearFailure,
                        selectedAppLanguage = selectedAppLanguage,
                        onAppLanguageSelected = ThemeSettingsRepository::setAppLanguage,
                        episodeReleaseNotificationsUiState = episodeReleaseNotificationsUiState,
                        tmdbSettings = tmdbSettings,
                        mdbListSettings = mdbListSettings,
                        debridSettings = debridSettings,
                        traktAuthUiState = traktAuthUiState,
                        simklAuthUiState = simklAuthUiState,
                        traktCommentsEnabled = traktCommentsEnabled,
                        mdbListConnected = mdbListConnected,
                        trackingSettingsUiState = trackingSettingsUiState,
                        homescreenHeroEnabled = homescreenSettingsUiState.heroEnabled,
                        homescreenShowCatalogType = homescreenSettingsUiState.showCatalogType,
                        homescreenHideUnreleasedContent = homescreenSettingsUiState.hideUnreleasedContent,
                        homescreenFollowAddonsOrder = homescreenSettingsUiState.followAddonsOrder,
                        homescreenItems = homescreenSettingsUiState.items,
                        homescreenCatalogLoading = addonManifestsLoading,
                        homescreenCatalogErrorMessage = addonManifestErrorMessage,
                        addonListRows = addonListRows,
                        metaScreenSettingsUiState = metaScreenSettingsUiState,
                        continueWatchingPreferencesUiState = continueWatchingPreferencesUiState,
                        posterCardStyleUiState = posterCardStyleUiState,
                        onSwitchProfile = onSwitchProfile,
                        onSupportersContributorsClick = openSupportersContributors,
                        onLicensesAttributionsClick = openLicensesAttributions,
                        onCheckForUpdatesClick = onCheckForUpdatesClick,
                        onTestUpdateBannerClick = onTestUpdateBannerClick,
                        onCollectionsClick = onCollectionsClick,
                        onWatchPartyClick = onWatchPartyClick,
                    )
                } else {
                    MobileSettingsScreen(
                        page = page,
                        scrollToTopRequests = scrollToTopRequests,
                        onPageChange = ::openPage,
                        onNavigateBack = ::navigateBack,
                        showInternalHeader = showInternalHeader,
                        rememberLastProfileEnabled = profileSettingsState.rememberLastProfileEnabled,
                        selectedTheme = selectedTheme,
                        onThemeSelected = ThemeSettingsRepository::setTheme,
                        amoledEnabled = amoledEnabled,
                        onAmoledToggle = ThemeSettingsRepository::setAmoled,
                        liquidGlassNativeTabBarSupported = liquidGlassNativeTabBarSupported,
                        appIconState = appIconState,
                        onAppIconSelected = onAppIconSelected,
                        onAppIconFailureDismissed = AppIconRepository::clearFailure,
                        selectedAppLanguage = selectedAppLanguage,
                        onAppLanguageSelected = ThemeSettingsRepository::setAppLanguage,
                        episodeReleaseNotificationsUiState = episodeReleaseNotificationsUiState,
                        tmdbSettings = tmdbSettings,
                        mdbListSettings = mdbListSettings,
                        debridSettings = debridSettings,
                        traktAuthUiState = traktAuthUiState,
                        simklAuthUiState = simklAuthUiState,
                        traktCommentsEnabled = traktCommentsEnabled,
                        mdbListConnected = mdbListConnected,
                        trackingSettingsUiState = trackingSettingsUiState,
                        homescreenHeroEnabled = homescreenSettingsUiState.heroEnabled,
                        homescreenShowCatalogType = homescreenSettingsUiState.showCatalogType,
                        homescreenHideUnreleasedContent = homescreenSettingsUiState.hideUnreleasedContent,
                        homescreenFollowAddonsOrder = homescreenSettingsUiState.followAddonsOrder,
                        homescreenItems = homescreenSettingsUiState.items,
                        homescreenCatalogLoading = addonManifestsLoading,
                        homescreenCatalogErrorMessage = addonManifestErrorMessage,
                        addonListRows = addonListRows,
                        metaScreenSettingsUiState = metaScreenSettingsUiState,
                        continueWatchingPreferencesUiState = continueWatchingPreferencesUiState,
                        posterCardStyleUiState = posterCardStyleUiState,
                        onSwitchProfile = onSwitchProfile,
                        onHomescreenClick = openHomescreen,
                        onCatalogsClick = openCatalogs,
                        onMetaScreenClick = openMetaScreen,
                        onContinueWatchingClick = openContinueWatching,
                        onAddonsClick = openAddons,
                        onPluginsClick = openPlugins,
                        onAccountClick = openAccount,
                        onSupportersContributorsClick = openSupportersContributors,
                        onLicensesAttributionsClick = openLicensesAttributions,
                        onCheckForUpdatesClick = onCheckForUpdatesClick,
                        onTestUpdateBannerClick = onTestUpdateBannerClick,
                        onCollectionsClick = onCollectionsClick,
                        onWatchPartyClick = onWatchPartyClick,
                    )
                }
            }
        }
    }
}

@Composable
private fun MobileSettingsScreen(
    page: SettingsPage,
    scrollToTopRequests: Flow<Unit>,
    onPageChange: (SettingsPage) -> Unit,
    onNavigateBack: () -> Unit,
    showInternalHeader: Boolean,
    rememberLastProfileEnabled: Boolean,
    selectedTheme: AppTheme,
    onThemeSelected: (AppTheme) -> Unit,
    amoledEnabled: Boolean,
    onAmoledToggle: (Boolean) -> Unit,
    liquidGlassNativeTabBarSupported: Boolean,
    appIconState: AppIconSettingsState,
    onAppIconSelected: (AppIconOption) -> Unit,
    onAppIconFailureDismissed: () -> Unit,
    selectedAppLanguage: AppLanguage,
    onAppLanguageSelected: (AppLanguage) -> Unit,
    episodeReleaseNotificationsUiState: EpisodeReleaseNotificationsUiState,
    tmdbSettings: TmdbSettings,
    mdbListSettings: MdbListSettings,
    debridSettings: DebridSettings,
    traktAuthUiState: TraktAuthUiState,
    simklAuthUiState: SimklAuthUiState,
    traktCommentsEnabled: Boolean,
    mdbListConnected: Boolean,
    trackingSettingsUiState: TrackingSettingsUiState,
    homescreenHeroEnabled: Boolean,
    homescreenShowCatalogType: Boolean,
    homescreenHideUnreleasedContent: Boolean,
    homescreenFollowAddonsOrder: Boolean,
    homescreenItems: List<HomeCatalogSettingsItem>,
    homescreenCatalogLoading: Boolean,
    homescreenCatalogErrorMessage: String?,
    addonListRows: List<AddonListRow>,
    metaScreenSettingsUiState: MetaScreenSettingsUiState,
    continueWatchingPreferencesUiState: ContinueWatchingPreferencesUiState,
    posterCardStyleUiState: PosterCardStyleUiState,
    onSwitchProfile: (() -> Unit)? = null,
    onHomescreenClick: () -> Unit = {},
    onCatalogsClick: () -> Unit = {},
    onMetaScreenClick: () -> Unit = {},
    onContinueWatchingClick: () -> Unit = {},
    onAddonsClick: () -> Unit = {},
    onPluginsClick: () -> Unit = {},
    onAccountClick: () -> Unit = {},
    onSupportersContributorsClick: () -> Unit = {},
    onLicensesAttributionsClick: () -> Unit = {},
    onCheckForUpdatesClick: (() -> Unit)? = null,
    onTestUpdateBannerClick: (() -> Unit)? = null,
    onCollectionsClick: () -> Unit = {},
    onWatchPartyClick: () -> Unit = {},
) {
    val saveableStateHolder = rememberSaveableStateHolder()
    saveableStateHolder.SaveableStateProvider(page.name) {
        var settingsSearchQuery by rememberSaveable { mutableStateOf("") }
        var rootSearchVisible by rememberSaveable { mutableStateOf(false) }
        var rootSearchRevealAnimating by rememberSaveable { mutableStateOf(false) }
        val listState = rememberLazyListState()
        ScreenActivityEffect(listState) { screenActive ->
            if (!screenActive) listState.stopScroll()
        }
        val hapticFeedback = LocalHapticFeedback.current
        val hapticScope = rememberCoroutineScope()
        val rootSearchRevealConnection = rememberSettingsRootSearchRevealConnection(
            page = page,
            listState = listState,
            query = settingsSearchQuery,
            searchVisible = rootSearchVisible,
        ) {
            rootSearchVisible = true
            rootSearchRevealAnimating = true
            hapticScope.launch {
                delay(SettingsSearchRevealHapticDelayMillis)
                hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
        fun openSearchTarget(target: SettingsSearchTarget) {
            when (target) {
                is SettingsSearchTarget.Page -> when (target.page) {
                    SettingsPage.Account -> onAccountClick()
                    SettingsPage.SupportersContributors -> {
                        if (AppFeaturePolicy.supportersContributorsPageEnabled) {
                            onSupportersContributorsClick()
                        }
                    }
                    SettingsPage.LicensesAttributions -> onLicensesAttributionsClick()
                    SettingsPage.ContinueWatching -> onContinueWatchingClick()
                    SettingsPage.Addons -> onAddonsClick()
                    SettingsPage.Plugins -> {
                        if (AppFeaturePolicy.pluginsEnabled) {
                            onPluginsClick()
                        }
                    }
                    SettingsPage.Homescreen -> onHomescreenClick()
                    SettingsPage.Catalogs -> onCatalogsClick()
                    SettingsPage.MetaScreen -> onMetaScreenClick()
                    else -> onPageChange(target.page)
                }
                SettingsSearchTarget.Collections -> onCollectionsClick()
                SettingsSearchTarget.SwitchProfile -> onSwitchProfile?.invoke()
                SettingsSearchTarget.CheckForUpdates -> onCheckForUpdatesClick?.invoke()
            }
        }

        LaunchedEffect(rootSearchRevealAnimating) {
            if (rootSearchRevealAnimating) {
                delay(SettingsSearchRevealAnimationMillis)
                rootSearchRevealAnimating = false
            }
        }

        LaunchedEffect(scrollToTopRequests) {
            scrollToTopRequests.collect {
                listState.animateScrollToItem(0)
            }
        }

        val watchPartyRowClick = watchPartyRow(onWatchPartyClick)
        OboyScreen(
            modifier = Modifier.nestedScroll(rootSearchRevealConnection),
            listState = listState,
            onReorder = ::moveSettingsListRow,
        ) {
            if (showInternalHeader) {
                stickyHeader {
                    val previousPage = page.previousPage()
                    OboyScreenHeader(
                        title = stringResource(page.titleRes),
                        onBack = previousPage?.let { { onNavigateBack() } },
                    )
                }
            } else {
                item { Spacer(modifier = Modifier.height(44.dp)) }
            }

            when (page) {
                SettingsPage.Root -> {
                    settingsSearchRootContent(
                        query = settingsSearchQuery,
                        entries = {
                            settingsSearchEntries(
                                isTablet = false,
                                pluginsEnabled = AppFeaturePolicy.pluginsEnabled,
                                supportersContributorsPageEnabled = AppFeaturePolicy.supportersContributorsPageEnabled,
                                accountDeletionEnabled = AppFeaturePolicy.accountDeletionEnabled,
                                personalMediaAddonCopyEnabled = AppFeaturePolicy.personalMediaAddonCopyEnabled,
                                liquidGlassNativeTabBarSupported = liquidGlassNativeTabBarSupported,
                                switchProfileAvailable = onSwitchProfile != null,
                                checkForUpdatesAvailable = onCheckForUpdatesClick != null,
                            )
                        },
                        isTablet = false,
                        showSearchField = rootSearchVisible,
                        animateSearchField = rootSearchRevealAnimating,
                        onQueryChange = { settingsSearchQuery = it },
                        onTargetClick = { openSearchTarget(it) },
                    )
                    if (settingsSearchQuery.isBlank()) {
                        settingsRootContent(
                            isTablet = false,
                            onPageClick = { openSearchTarget(SettingsSearchTarget.Page(it)) },
                            onSwitchProfileClick = onSwitchProfile,
                            onWatchPartyClick = watchPartyRowClick,
                        )
                    }
                }
                SettingsPage.Account -> accountSettingsContent(
                    isTablet = false,
                )
                SettingsPage.SupportersContributors -> {
                    if (AppFeaturePolicy.supportersContributorsPageEnabled) {
                        supportersContributorsContent(isTablet = false)
                    }
                }
                SettingsPage.LicensesAttributions -> licensesAttributionsContent(
                    isTablet = false,
                )
                SettingsPage.Playback,
                SettingsPage.PlaybackPlayer,
                SettingsPage.PlaybackStreamSelection,
                SettingsPage.PlaybackUpNext,
                SettingsPage.PlaybackSkipSegments,
                SettingsPage.PlaybackInterface,
                SettingsPage.PlaybackAudio,
                SettingsPage.PlaybackSubtitles,
                SettingsPage.PlaybackVideo,
                SettingsPage.PlaybackBuffer,
                SettingsPage.PlaybackP2p -> playbackSettingsContent(
                    isTablet = false,
                    page = page,
                    onPageChange = onPageChange,
                )
                SettingsPage.Streams -> streamsSettingsContent(
                    isTablet = false,
                )
                SettingsPage.Appearance -> appearanceSettingsContent(
                    isTablet = false,
                    selectedTheme = selectedTheme,
                    onThemeSelected = onThemeSelected,
                    amoledEnabled = amoledEnabled,
                    onAmoledToggle = onAmoledToggle,
                    appIconState = appIconState,
                    onAppIconSelected = onAppIconSelected,
                    onAppIconFailureDismissed = onAppIconFailureDismissed,
                    selectedAppLanguage = selectedAppLanguage,
                    onAppLanguageSelected = onAppLanguageSelected,
                )
                SettingsPage.Layout -> layoutSettingsContent(
                    isTablet = false,
                    liquidGlassNativeTabBarSupported = liquidGlassNativeTabBarSupported,
                    onHomescreenClick = onHomescreenClick,
                    onMetaScreenClick = onMetaScreenClick,
                    onStreamsClick = { onPageChange(SettingsPage.Streams) },
                    onContinueWatchingClick = onContinueWatchingClick,
                    onPosterCustomizationClick = { onPageChange(SettingsPage.PosterCustomization) },
                )
                SettingsPage.About -> aboutSettingsContent(
                    isTablet = false,
                    onSupportersContributorsClick = onSupportersContributorsClick,
                    onLicensesAttributionsClick = onLicensesAttributionsClick,
                    onCheckForUpdatesClick = onCheckForUpdatesClick,
                    onTestUpdateBannerClick = onTestUpdateBannerClick,
                    showSupportersContributorsPage = AppFeaturePolicy.supportersContributorsPageEnabled,
                )
                SettingsPage.Backup -> backupSettingsContent()
                SettingsPage.Sports -> sportsSettingsContent()
                SettingsPage.Music -> musicSettingsContent(isTablet = false, onAddonsClick = onAddonsClick)
                SettingsPage.Advanced -> advancedSettingsContent(
                    isTablet = false,
                    rememberLastProfileEnabled = rememberLastProfileEnabled,
                )
                SettingsPage.Notifications -> notificationsSettingsContent(
                    isTablet = false,
                    uiState = episodeReleaseNotificationsUiState,
                )
                SettingsPage.ContinueWatching -> continueWatchingSettingsContent(
                    isTablet = false,
                    isVisible = continueWatchingPreferencesUiState.isVisible,
                    style = continueWatchingPreferencesUiState.style,
                    upNextFromFurthestEpisode = continueWatchingPreferencesUiState.upNextFromFurthestEpisode,
                    useEpisodeThumbnails = continueWatchingPreferencesUiState.useEpisodeThumbnails,
                    showUnairedNextUp = continueWatchingPreferencesUiState.showUnairedNextUp,
                    showPremieresInCw = continueWatchingPreferencesUiState.showPremieresInCw,
                    blurNextUp = continueWatchingPreferencesUiState.blurNextUp,
                    showResumePromptOnLaunch = continueWatchingPreferencesUiState.showResumePromptOnLaunch,
                    sortMode = continueWatchingPreferencesUiState.sortMode,
                    clickAction = continueWatchingPreferencesUiState.clickAction,
                )
                SettingsPage.PosterCustomization -> posterCustomizationSettingsContent(
                    isTablet = false,
                    uiState = posterCardStyleUiState,
                )
                SettingsPage.ContentDiscovery -> contentDiscoveryContent(
                    isTablet = false,
                    showPluginsEntry = AppFeaturePolicy.pluginsEnabled,
                    onAddonsClick = onAddonsClick,
                    onPluginsClick = onPluginsClick,
                    onMediaServersClick = { onPageChange(SettingsPage.MediaServers) },
                    onCatalogsClick = onCatalogsClick,
                    onCollectionsClick = onCollectionsClick,
                )
                SettingsPage.Usenet -> usenetSettingsContent(
                    isTablet = false,
                    onSortingClick = { onPageChange(SettingsPage.UsenetSorting) },
                    onDiagnosticsClick = { onPageChange(SettingsPage.UsenetDiagnostics) },
                    onStatsClick = { onPageChange(SettingsPage.UsenetStats) },
                )
                SettingsPage.UsenetSorting -> usenetSortingContent(isTablet = false)
                SettingsPage.UsenetDiagnostics -> usenetDiagnosticsContent(isTablet = false)
                SettingsPage.UsenetStats -> usenetStatsContent(isTablet = false)
                SettingsPage.Addons -> addonsSettingsContent(addonListRows)
                SettingsPage.MediaServers -> mediaServersSettingsContent(
                    isTablet = false,
                    onServerClick = { onPageChange(SettingsPage.MediaServer) },
                )
                SettingsPage.MediaServer -> mediaServerSettingsContent(
                    isTablet = false,
                    onBack = onNavigateBack,
                )
                SettingsPage.Plugins -> if (AppFeaturePolicy.pluginsEnabled) pluginsSettingsContent() else addonsSettingsContent(addonListRows)
                SettingsPage.Homescreen -> homescreenSettingsContent(
                    isTablet = false,
                    heroEnabled = homescreenHeroEnabled,
                    showCatalogType = homescreenShowCatalogType,
                    hideUnreleasedContent = homescreenHideUnreleasedContent,
                    items = homescreenItems,
                )
                SettingsPage.Catalogs -> catalogsSettingsContent(
                    isTablet = false,
                    followAddonsOrder = homescreenFollowAddonsOrder,
                    items = homescreenItems,
                    isCatalogLoading = homescreenCatalogLoading,
                    catalogErrorMessage = homescreenCatalogErrorMessage,
                )
                SettingsPage.MetaScreen -> metaScreenSettingsContent(
                    isTablet = false,
                    uiState = metaScreenSettingsUiState,
                )
                SettingsPage.Integrations -> integrationsContent(
                    isTablet = false,
                    onTmdbClick = { onPageChange(SettingsPage.TmdbEnrichment) },
                    onMdbListClick = { onPageChange(SettingsPage.MdbListRatings) },
                    onDebridClick = { onPageChange(SettingsPage.Debrid) },
                    onUsenetClick = { onPageChange(SettingsPage.Usenet) },
                )
                SettingsPage.TmdbEnrichment -> tmdbSettingsContent(
                    isTablet = false,
                    settings = tmdbSettings,
                )
                SettingsPage.MdbListRatings -> mdbListSettingsContent(
                    isTablet = false,
                    settings = mdbListSettings,
                )
                SettingsPage.Debrid -> debridSettingsContent(
                    isTablet = false,
                    settings = debridSettings,
                )
                SettingsPage.TraktAuthentication -> trackingSettingsContent(
                    isTablet = false,
                    traktUiState = traktAuthUiState,
                    simklUiState = simklAuthUiState,
                    settingsUiState = trackingSettingsUiState,
                    commentsEnabled = traktCommentsEnabled,
                    mdbListConnected = mdbListConnected,
                    onCommentsEnabledChange = TraktCommentsSettings::setEnabled,
                )
            }
        }
    }
}

@Composable
private fun rememberSettingsRootSearchRevealConnection(
    page: SettingsPage,
    listState: LazyListState,
    query: String,
    searchVisible: Boolean,
    onReveal: () -> Unit,
): NestedScrollConnection {
    val revealThresholdPx = with(LocalDensity.current) { SettingsSearchRevealThreshold.toPx() }
    val currentOnReveal by rememberUpdatedState(onReveal)
    var pullDistancePx by remember(page) { mutableStateOf(0f) }
    var revealTriggered by remember(page) { mutableStateOf(false) }

    return remember(page, listState, query, searchVisible, revealThresholdPx) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                val isRootAtTop = page == SettingsPage.Root &&
                    listState.firstVisibleItemIndex == 0 &&
                    listState.firstVisibleItemScrollOffset == 0
                val canRevealSearch = isRootAtTop && !searchVisible && !revealTriggered && query.isBlank()

                if (canRevealSearch && available.y > 0f) {
                    pullDistancePx += available.y
                    if (pullDistancePx >= revealThresholdPx) {
                        pullDistancePx = 0f
                        revealTriggered = true
                        currentOnReveal()
                    }
                } else if (!isRootAtTop || available.y < 0f) {
                    pullDistancePx = 0f
                }

                return Offset.Zero
            }
        }
    }
}

@Composable
private fun TabletSettingsScreen(
    page: SettingsPage,
    scrollToTopRequests: Flow<Unit>,
    onPageChange: (SettingsPage) -> Unit,
    onNavigateBack: () -> Unit,
    showInternalHeader: Boolean,
    rememberLastProfileEnabled: Boolean,
    selectedTheme: AppTheme,
    onThemeSelected: (AppTheme) -> Unit,
    amoledEnabled: Boolean,
    onAmoledToggle: (Boolean) -> Unit,
    liquidGlassNativeTabBarSupported: Boolean,
    appIconState: AppIconSettingsState,
    onAppIconSelected: (AppIconOption) -> Unit,
    onAppIconFailureDismissed: () -> Unit,
    selectedAppLanguage: AppLanguage,
    onAppLanguageSelected: (AppLanguage) -> Unit,
    episodeReleaseNotificationsUiState: EpisodeReleaseNotificationsUiState,
    tmdbSettings: TmdbSettings,
    mdbListSettings: MdbListSettings,
    debridSettings: DebridSettings,
    traktAuthUiState: TraktAuthUiState,
    simklAuthUiState: SimklAuthUiState,
    traktCommentsEnabled: Boolean,
    mdbListConnected: Boolean,
    trackingSettingsUiState: TrackingSettingsUiState,
    homescreenHeroEnabled: Boolean,
    homescreenShowCatalogType: Boolean,
    homescreenHideUnreleasedContent: Boolean,
    homescreenFollowAddonsOrder: Boolean,
    homescreenItems: List<HomeCatalogSettingsItem>,
    homescreenCatalogLoading: Boolean,
    homescreenCatalogErrorMessage: String?,
    addonListRows: List<AddonListRow>,
    metaScreenSettingsUiState: MetaScreenSettingsUiState,
    continueWatchingPreferencesUiState: ContinueWatchingPreferencesUiState,
    posterCardStyleUiState: PosterCardStyleUiState,
    onSwitchProfile: (() -> Unit)? = null,
    onSupportersContributorsClick: () -> Unit = {},
    onLicensesAttributionsClick: () -> Unit = {},
    onCheckForUpdatesClick: (() -> Unit)? = null,
    onTestUpdateBannerClick: (() -> Unit)? = null,
    onCollectionsClick: () -> Unit = {},
    onWatchPartyClick: () -> Unit = {},
) {
    var selectedCategory by rememberSaveable { mutableStateOf(SettingsCategory.Look.name) }
    val activeCategory = settingsCategoryForName(selectedCategory)
    val statusBarPadding = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // On other wide screens the floating bar sits here.
    val topOffset = if (DeviceMode.isTv) 28.dp else max(statusBarPadding + 24.dp, 48.dp) + 64.dp

    // A phone held sideways: the list starts higher so more of it shows. The floating bar is beside it.
    val shortScreen = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < 480.dp
    val listTop = if (shortScreen) statusBarPadding + 24.dp else topOffset

    LaunchedEffect(page) {
        if (page.opensInlineOnTablet) {
            selectedCategory = page.category.name
        }
    }

    fun openInlinePage(page: SettingsPage) {
        selectedCategory = page.category.name
        onPageChange(page)
    }

    fun openCategory(category: SettingsCategory) {
        selectedCategory = category.name
        if (page != SettingsPage.Root) onPageChange(SettingsPage.Root)
    }

    val saveableStateHolder = rememberSaveableStateHolder()
    val categoryPane = remember { TvSidePane() }
    val pageFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    Row(modifier = Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier
                .width(if (DeviceMode.isTv) 220.dp else 280.dp)
                .fillMaxSize(),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .tvSidePane(categoryPane, onRight = { pageFocus.requestFocus() })
                    .verticalScroll(rememberScrollState())
                    .padding(top = listTop, bottom = 24.dp + LocalOboyBottomNavigationOverlayPadding.current),
            ) {
                Text(
                    text = stringResource(Res.string.compose_settings_page_root),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .padding(bottom = if (shortScreen) 12.dp else 20.dp),
                    style = if (shortScreen) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displayLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                Spacer(modifier = Modifier.height(10.dp))
                SettingsCategory.entries.forEach { category ->
                    SettingsSidebarItem(
                        label = stringResource(category.labelRes),
                        icon = category.icon,
                        selected = category == activeCategory,
                        modifier = Modifier
                            .tvSidePaneEntry(categoryPane, category == activeCategory)
                            .then(
                                // With a remote the page follows the highlight, so there is nothing to confirm.
                                if (DeviceMode.usesRemote) Modifier.onFocusChanged {
                                    if (it.isFocused && categoryPane.isOpen && category != activeCategory) openCategory(category)
                                } else Modifier,
                            ),
                        onClick = {
                            openCategory(category)
                            if (DeviceMode.usesRemote) pageFocus.requestFocus()
                        },
                    )
                }
            }
        }

        saveableStateHolder.SaveableStateProvider(page.name) {
            var settingsSearchQuery by rememberSaveable { mutableStateOf("") }
            var rootSearchVisible by rememberSaveable { mutableStateOf(false) }
            var rootSearchRevealAnimating by rememberSaveable { mutableStateOf(false) }
            val hapticFeedback = LocalHapticFeedback.current
            val hapticScope = rememberCoroutineScope()
            fun openSearchTarget(target: SettingsSearchTarget) {
                when (target) {
                    is SettingsSearchTarget.Page -> {
                        if (target.page.isEnabledByPolicy()) {
                            openInlinePage(target.page)
                        }
                    }
                    SettingsSearchTarget.Collections -> onCollectionsClick()
                    SettingsSearchTarget.SwitchProfile -> onSwitchProfile?.invoke()
                    SettingsSearchTarget.CheckForUpdates -> onCheckForUpdatesClick?.invoke()
                }
            }

            val listState = rememberLazyListState()
            ScreenActivityEffect(listState) { screenActive ->
                if (!screenActive) listState.stopScroll()
            }
            val bottomOverlayPadding = LocalOboyBottomNavigationOverlayPadding.current
            val rootSearchRevealConnection = rememberSettingsRootSearchRevealConnection(
                page = page,
                listState = listState,
                query = settingsSearchQuery,
                searchVisible = rootSearchVisible,
            ) {
                rootSearchVisible = true
                rootSearchRevealAnimating = true
                hapticScope.launch {
                    delay(SettingsSearchRevealHapticDelayMillis)
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
            LaunchedEffect(rootSearchRevealAnimating) {
                if (rootSearchRevealAnimating) {
                    delay(SettingsSearchRevealAnimationMillis)
                    rootSearchRevealAnimating = false
                }
            }
            LaunchedEffect(scrollToTopRequests) {
                scrollToTopRequests.collect {
                    listState.animateScrollToItem(0)
                }
            }
            val watchPartyRowClick = watchPartyRow(onWatchPartyClick)
            TvFocusKeeper(
                modifier = Modifier.fillMaxSize().tvLeftOpens(focusManager, categoryPane::open),
                active = !categoryPane.isOpen,
                requester = pageFocus,
            ) {
            OboyReorderableLazyColumn(
                state = listState,
                onReorder = ::moveSettingsListRow,
                itemSpacing = 18.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(rootSearchRevealConnection),
                contentPadding = PaddingValues(
                    start = 40.dp,
                    top = topOffset,
                    end = 40.dp,
                    bottom = 40.dp + bottomOverlayPadding,
                ),
                scrollThresholdPadding = PaddingValues(top = topOffset, bottom = bottomOverlayPadding),
            ) {
                if (showInternalHeader) {
                    item {
                        val previousPage = page.previousPage()
                        TabletPageHeader(
                            title = if (page == SettingsPage.Root) {
                                if (settingsSearchQuery.isBlank()) {
                                    stringResource(activeCategory.labelRes)
                                } else {
                                    stringResource(Res.string.compose_settings_page_root)
                                }
                            } else {
                                stringResource(page.titleRes)
                            },
                            showBack = previousPage != null && !DeviceMode.isTv,
                            onBack = onNavigateBack,
                        )
                    }
                }
                when (page) {
                    SettingsPage.Root -> {
                        settingsSearchRootContent(
                            query = settingsSearchQuery,
                            entries = {
                                settingsSearchEntries(
                                    isTablet = true,
                                    pluginsEnabled = AppFeaturePolicy.pluginsEnabled,
                                    supportersContributorsPageEnabled = AppFeaturePolicy.supportersContributorsPageEnabled,
                                    accountDeletionEnabled = AppFeaturePolicy.accountDeletionEnabled,
                                    personalMediaAddonCopyEnabled = AppFeaturePolicy.personalMediaAddonCopyEnabled,
                                    liquidGlassNativeTabBarSupported = liquidGlassNativeTabBarSupported,
                                    switchProfileAvailable = onSwitchProfile != null,
                                    checkForUpdatesAvailable = onCheckForUpdatesClick != null,
                                )
                            },
                            isTablet = true,
                            showSearchField = rootSearchVisible,
                            animateSearchField = rootSearchRevealAnimating,
                            onQueryChange = { settingsSearchQuery = it },
                            onTargetClick = { openSearchTarget(it) },
                        )
                        if (settingsSearchQuery.isBlank()) {
                            settingsRootContent(
                                isTablet = true,
                                onPageClick = ::openInlinePage,
                                onSwitchProfileClick = onSwitchProfile,
                                onWatchPartyClick = watchPartyRowClick,
                                category = activeCategory,
                            )
                        }
                    }
                    SettingsPage.Account -> accountSettingsContent(
                        isTablet = true,
                    )
                    SettingsPage.SupportersContributors -> {
                        if (AppFeaturePolicy.supportersContributorsPageEnabled) {
                            supportersContributorsContent(isTablet = true)
                        }
                    }
                    SettingsPage.LicensesAttributions -> licensesAttributionsContent(
                        isTablet = true,
                    )
                    SettingsPage.Playback,
                    SettingsPage.PlaybackPlayer,
                    SettingsPage.PlaybackStreamSelection,
                    SettingsPage.PlaybackUpNext,
                    SettingsPage.PlaybackSkipSegments,
                    SettingsPage.PlaybackInterface,
                    SettingsPage.PlaybackAudio,
                    SettingsPage.PlaybackSubtitles,
                    SettingsPage.PlaybackVideo,
                    SettingsPage.PlaybackBuffer,
                    SettingsPage.PlaybackP2p -> playbackSettingsContent(
                        isTablet = true,
                        page = page,
                        onPageChange = ::openInlinePage,
                    )
                    SettingsPage.Streams -> streamsSettingsContent(
                        isTablet = true,
                    )
                    SettingsPage.Appearance -> appearanceSettingsContent(
                        isTablet = true,
                        selectedTheme = selectedTheme,
                        onThemeSelected = onThemeSelected,
                        amoledEnabled = amoledEnabled,
                        onAmoledToggle = onAmoledToggle,
                        appIconState = appIconState,
                        onAppIconSelected = onAppIconSelected,
                        onAppIconFailureDismissed = onAppIconFailureDismissed,
                        selectedAppLanguage = selectedAppLanguage,
                        onAppLanguageSelected = onAppLanguageSelected,
                    )
                    SettingsPage.Layout -> layoutSettingsContent(
                        isTablet = true,
                        liquidGlassNativeTabBarSupported = liquidGlassNativeTabBarSupported,
                        onHomescreenClick = { openInlinePage(SettingsPage.Homescreen) },
                        onMetaScreenClick = { openInlinePage(SettingsPage.MetaScreen) },
                        onStreamsClick = { openInlinePage(SettingsPage.Streams) },
                        onContinueWatchingClick = { openInlinePage(SettingsPage.ContinueWatching) },
                        onPosterCustomizationClick = { openInlinePage(SettingsPage.PosterCustomization) },
                    )
                    SettingsPage.About -> aboutSettingsContent(
                        isTablet = true,
                        onSupportersContributorsClick = { openInlinePage(SettingsPage.SupportersContributors) },
                        onLicensesAttributionsClick = { openInlinePage(SettingsPage.LicensesAttributions) },
                        onCheckForUpdatesClick = onCheckForUpdatesClick,
                        onTestUpdateBannerClick = onTestUpdateBannerClick,
                        showSupportersContributorsPage = AppFeaturePolicy.supportersContributorsPageEnabled,
                    )
                    SettingsPage.Backup -> backupSettingsContent()
                SettingsPage.Sports -> sportsSettingsContent()
                SettingsPage.Music -> musicSettingsContent(isTablet = true, onAddonsClick = { openInlinePage(SettingsPage.Addons) })
                    SettingsPage.Advanced -> advancedSettingsContent(
                        isTablet = true,
                        rememberLastProfileEnabled = rememberLastProfileEnabled,
                    )
                    SettingsPage.Notifications -> notificationsSettingsContent(
                        isTablet = true,
                        uiState = episodeReleaseNotificationsUiState,
                    )
                    SettingsPage.ContinueWatching -> continueWatchingSettingsContent(
                        isTablet = true,
                        isVisible = continueWatchingPreferencesUiState.isVisible,
                        style = continueWatchingPreferencesUiState.style,
                        upNextFromFurthestEpisode = continueWatchingPreferencesUiState.upNextFromFurthestEpisode,
                        useEpisodeThumbnails = continueWatchingPreferencesUiState.useEpisodeThumbnails,
                        showUnairedNextUp = continueWatchingPreferencesUiState.showUnairedNextUp,
                        showPremieresInCw = continueWatchingPreferencesUiState.showPremieresInCw,
                        blurNextUp = continueWatchingPreferencesUiState.blurNextUp,
                        showResumePromptOnLaunch = continueWatchingPreferencesUiState.showResumePromptOnLaunch,
                        sortMode = continueWatchingPreferencesUiState.sortMode,
                        clickAction = continueWatchingPreferencesUiState.clickAction,
                    )
                    SettingsPage.PosterCustomization -> posterCustomizationSettingsContent(
                        isTablet = true,
                        uiState = posterCardStyleUiState,
                    )
                    SettingsPage.ContentDiscovery -> contentDiscoveryContent(
                        isTablet = true,
                        showPluginsEntry = AppFeaturePolicy.pluginsEnabled,
                        onAddonsClick = { openInlinePage(SettingsPage.Addons) },
                        onPluginsClick = { openInlinePage(SettingsPage.Plugins) },
                        onMediaServersClick = { openInlinePage(SettingsPage.MediaServers) },
                        onCatalogsClick = { openInlinePage(SettingsPage.Catalogs) },
                        onCollectionsClick = onCollectionsClick,
                    )
                    SettingsPage.Usenet -> usenetSettingsContent(
                        isTablet = true,
                        onSortingClick = { openInlinePage(SettingsPage.UsenetSorting) },
                        onDiagnosticsClick = { openInlinePage(SettingsPage.UsenetDiagnostics) },
                        onStatsClick = { openInlinePage(SettingsPage.UsenetStats) },
                    )
                    SettingsPage.UsenetSorting -> usenetSortingContent(isTablet = true)
                    SettingsPage.UsenetDiagnostics -> usenetDiagnosticsContent(isTablet = true)
                    SettingsPage.UsenetStats -> usenetStatsContent(isTablet = true)
                    SettingsPage.Addons -> addonsSettingsContent(addonListRows)
                    SettingsPage.MediaServers -> mediaServersSettingsContent(
                        isTablet = true,
                        onServerClick = { openInlinePage(SettingsPage.MediaServer) },
                    )
                    SettingsPage.MediaServer -> mediaServerSettingsContent(
                        isTablet = true,
                        onBack = onNavigateBack,
                    )
                    SettingsPage.Plugins -> if (AppFeaturePolicy.pluginsEnabled) pluginsSettingsContent() else addonsSettingsContent(addonListRows)
                    SettingsPage.Homescreen -> homescreenSettingsContent(
                        isTablet = true,
                        heroEnabled = homescreenHeroEnabled,
                        showCatalogType = homescreenShowCatalogType,
                        hideUnreleasedContent = homescreenHideUnreleasedContent,
                        items = homescreenItems,
                    )
                    SettingsPage.Catalogs -> catalogsSettingsContent(
                        isTablet = true,
                        followAddonsOrder = homescreenFollowAddonsOrder,
                        items = homescreenItems,
                        isCatalogLoading = homescreenCatalogLoading,
                        catalogErrorMessage = homescreenCatalogErrorMessage,
                    )
                    SettingsPage.MetaScreen -> metaScreenSettingsContent(
                        isTablet = true,
                        uiState = metaScreenSettingsUiState,
                    )
                    SettingsPage.Integrations -> integrationsContent(
                        isTablet = true,
                        onTmdbClick = { onPageChange(SettingsPage.TmdbEnrichment) },
                        onMdbListClick = { onPageChange(SettingsPage.MdbListRatings) },
                        onDebridClick = { onPageChange(SettingsPage.Debrid) },
                        onUsenetClick = { onPageChange(SettingsPage.Usenet) },
                    )
                    SettingsPage.TmdbEnrichment -> tmdbSettingsContent(
                        isTablet = true,
                        settings = tmdbSettings,
                    )
                    SettingsPage.MdbListRatings -> mdbListSettingsContent(
                        isTablet = true,
                        settings = mdbListSettings,
                    )
                    SettingsPage.Debrid -> debridSettingsContent(
                        isTablet = true,
                        settings = debridSettings,
                    )
                    SettingsPage.TraktAuthentication -> trackingSettingsContent(
                        isTablet = true,
                        traktUiState = traktAuthUiState,
                        simklUiState = simklAuthUiState,
                        settingsUiState = trackingSettingsUiState,
                        commentsEnabled = traktCommentsEnabled,
                        mdbListConnected = mdbListConnected,
                        onCommentsEnabledChange = TraktCommentsSettings::setEnabled,
                    )
                }
            }
            }
        }
    }
}
