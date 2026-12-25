package tv.oboy.app

import androidx.compose.foundation.background
import tv.oboy.app.core.tv.tvLeftOpens
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tv.oboy.app.core.ui.LocalOboyBottomNavigationOverlayPadding
import tv.oboy.app.core.ui.LocalOboyNavBarScrollState
import tv.oboy.app.core.ui.OboyNavBarScrollState
import tv.oboy.app.core.ui.OboyClassicNavigationBar
import tv.oboy.app.core.ui.FloatingNavigationBar
import tv.oboy.app.core.ui.FloatingNavigationItem
import tv.oboy.app.core.ui.PlatformBackHandler
import tv.oboy.app.core.ui.oboySafeBottomPadding
import tv.oboy.app.features.music.MusicMiniPlayer
import tv.oboy.app.features.music.MusicMiniPlayerHeight
import tv.oboy.app.features.music.MusicPlayer
import tv.oboy.app.core.ui.rememberOboyNavBarScrollState
import tv.oboy.app.features.profiles.OboyProfile
import tv.oboy.app.features.profiles.ProfileSwitcherTab
import tv.oboy.app.features.settings.NavBarStyle
import tv.oboy.app.features.settings.ThemeSettingsRepository
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import oboy.composeapp.generated.resources.Res
import oboy.composeapp.generated.resources.compose_nav_home
import oboy.composeapp.generated.resources.compose_nav_library
import oboy.composeapp.generated.resources.compose_nav_music
import oboy.composeapp.generated.resources.compose_nav_profile
import oboy.composeapp.generated.resources.compose_nav_search
import oboy.composeapp.generated.resources.sidebar_library
import oboy.composeapp.generated.resources.sidebar_music
import oboy.composeapp.generated.resources.sidebar_search
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun MainTabsDestination(
    selectedTab: AppScreenTab,
    initialHomeReady: Boolean,
    rootRouteActive: Boolean,
    useTabletFloatingTabBar: Boolean,
    useNativeNavigation: Boolean,
    useNativeTabBar: Boolean,
    liquidGlassNativeTabBarSupported: Boolean,
    liquidGlassNativeTabBarEnabled: Boolean,
    requests: AppTabRequests,
    state: AppTabState,
    actions: (isTabletLayout: Boolean) -> AppTabActions,
    onBack: () -> Unit,
    onTabSelected: (AppScreenTab) -> Unit,
    onProfileSelected: (OboyProfile) -> Unit,
    onAddProfileRequested: () -> Unit,
    onExitClick: () -> Unit,
) {
    val sideMenu = remember { tv.oboy.app.core.tv.TvSidePane() }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val pageFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    PlatformBackHandler(enabled = rootRouteActive) {
        // On a TV, Back first goes to the menu, and from there Home or out of the app.
        if (!tv.oboy.app.core.tv.DeviceMode.usesRemote || sideMenu.isOpen || !sideMenu.open()) onBack()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTabletLayout = useTabletFloatingTabBar || maxWidth >= 768.dp
        val tabActions = remember(actions, isTabletLayout) { actions(isTabletLayout) }
        val useNativeBottomTabs = if (useNativeNavigation) {
            useNativeTabBar
        } else {
            liquidGlassNativeTabBarSupported && liquidGlassNativeTabBarEnabled && initialHomeReady
        }
        val tabsRouteActive = rootRouteActive
        tv.oboy.app.core.tv.NavLayoutSettings.ensureLoaded()
        val appLayout by tv.oboy.app.core.tv.NavLayoutSettings.layout.collectAsStateWithLifecycle()
        val freboyLayout = appLayout == tv.oboy.app.core.tv.AppLayout.CLASSIC
        val freboyRail = freboyLayout && (tv.oboy.app.core.tv.DeviceMode.isTv || (isTabletLayout && !useNativeBottomTabs))
        // Freboy TV on phones: its labelled tab bar docked at the bottom.
        val freboyPhone = freboyLayout && !tv.oboy.app.core.tv.DeviceMode.isTv && !isTabletLayout && !useNativeBottomTabs
        val tvInterface = tv.oboy.app.core.tv.usesTvInterface()
        val useSideMenu = tv.oboy.app.core.tv.DeviceMode.isTv || freboyRail || tvInterface ||
            (isTabletLayout && appLayout == tv.oboy.app.core.tv.AppLayout.SIDE_MENU && !useNativeBottomTabs)
        val sideMenuWidth = when {
            !useSideMenu -> 0.dp
            tvInterface -> tv.oboy.app.core.tv.TvRailWidth
            else -> tv.oboy.app.core.tv.SideMenuCollapsedWidth
        }
        val navBarScrollState = rememberOboyNavBarScrollState()
        val navBarHazeState = rememberHazeState()
        val navBarStyleSetting by remember { ThemeSettingsRepository.navBarStyle }.collectAsStateWithLifecycle()
        val themeStyle = tv.oboy.app.core.ui.LocalThemeStyle.current
        // Pure glass always uses the floating glass tab bar with its magnifying lens.
        val navStyle = when {
            freboyPhone -> NavBarStyle.CLASSIC
            themeStyle == tv.oboy.app.core.ui.ThemeStyle.PURE_GLASS && navBarStyleSetting == NavBarStyle.CLASSIC -> NavBarStyle.ADAPTIVE
            else -> navBarStyleSetting
        }
        val navBarGlowEnabled by ThemeSettingsRepository.navBarGlowEnabled.collectAsStateWithLifecycle()
        val floatingNavigationItems = listOf(
            FloatingNavigationItem(
                selected = selectedTab == AppScreenTab.Home,
                onClick = { onTabSelected(AppScreenTab.Home) },
                icon = Icons.Filled.Home,
                label = stringResource(Res.string.compose_nav_home),
            ),
            FloatingNavigationItem(
                selected = selectedTab == AppScreenTab.LiveTv,
                onClick = { onTabSelected(AppScreenTab.LiveTv) },
                icon = Icons.Filled.LiveTv,
                label = "Live TV",
            ),
            FloatingNavigationItem(
                selected = selectedTab == AppScreenTab.Music,
                onClick = { onTabSelected(AppScreenTab.Music) },
                drawable = Res.drawable.sidebar_music,
                label = stringResource(Res.string.compose_nav_music),
            ),
            FloatingNavigationItem(
                selected = selectedTab == AppScreenTab.Library,
                onClick = { onTabSelected(AppScreenTab.Library) },
                drawable = Res.drawable.sidebar_library,
                label = stringResource(Res.string.compose_nav_library),
            ),
            FloatingNavigationItem(
                selected = selectedTab == AppScreenTab.Settings,
                onClick = { onTabSelected(AppScreenTab.Settings) },
                label = stringResource(Res.string.compose_nav_profile),
                content = { onClick ->
                    ProfileSwitcherTab(
                        selected = selectedTab == AppScreenTab.Settings,
                        onClick = onClick,
                        onProfileSelected = onProfileSelected,
                        onAddProfileRequested = onAddProfileRequested,
                        hazeState = navBarHazeState,
                        popupBelowAnchor = isTabletLayout,
                    )
                },
            ),
        )

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .alpha(if (initialHomeReady) 1f else 0f),
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            bottomBar = {
                if (!useSideMenu && !isTabletLayout && !useNativeBottomTabs && navStyle == NavBarStyle.CLASSIC) {
                    OboyClassicNavigationBar {
                        NavItem(
                            selected = selectedTab == AppScreenTab.Home,
                            onClick = { onTabSelected(AppScreenTab.Home) },
                            icon = Icons.Filled.Home,
                            contentDescription = stringResource(Res.string.compose_nav_home),
                            label = if (freboyPhone) "Home" else null,
                        )
                        NavItem(
                            selected = selectedTab == AppScreenTab.LiveTv,
                            onClick = { onTabSelected(AppScreenTab.LiveTv) },
                            icon = Icons.Filled.LiveTv,
                            contentDescription = "Live TV",
                            label = if (freboyPhone) "Live" else null,
                        )
                        NavItem(
                            selected = selectedTab == AppScreenTab.Music,
                            onClick = { onTabSelected(AppScreenTab.Music) },
                            icon = Res.drawable.sidebar_music,
                            contentDescription = stringResource(Res.string.compose_nav_music),
                            label = if (freboyPhone) stringResource(Res.string.compose_nav_music) else null,
                        )
                        NavItem(
                            selected = selectedTab == AppScreenTab.Library,
                            onClick = { onTabSelected(AppScreenTab.Library) },
                            icon = Res.drawable.sidebar_library,
                            contentDescription = stringResource(Res.string.compose_nav_library),
                            label = if (freboyPhone) "Library" else null,
                        )
                        NavItem(
                            selected = selectedTab == AppScreenTab.Settings,
                            onClick = { onTabSelected(AppScreenTab.Settings) },
                            label = if (freboyPhone) "Settings" else null,
                        ) {
                            ProfileSwitcherTab(
                                selected = selectedTab == AppScreenTab.Settings,
                                onClick = { onTabSelected(AppScreenTab.Settings) },
                                onProfileSelected = onProfileSelected,
                                onAddProfileRequested = onAddProfileRequested,
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize()) {
                val musicState by MusicPlayer.state.collectAsStateWithLifecycle()
                val musicOn = musicState.track != null
                val musicBarHeight = if (musicOn) MusicMiniPlayerHeight else 0.dp
                val tabBarOverlay = if (useNativeBottomTabs) 49.dp else if (!isTabletLayout && navStyle != NavBarStyle.CLASSIC) 72.dp else 0.dp
                CompositionLocalProvider(
                    LocalOboyBottomNavigationOverlayPadding provides tabBarOverlay + musicBarHeight,
                    LocalOboyNavBarScrollState provides navBarScrollState,
                    tv.oboy.app.core.ui.LocalVerticalBarWidth provides sideMenuWidth,
                ) {
                    tv.oboy.app.core.tv.TvFocusKeeper(
                        modifier = Modifier.fillMaxSize().tvLeftOpens(focusManager, sideMenu::open),
                        active = rootRouteActive && initialHomeReady && !sideMenu.isOpen,
                        requester = pageFocus,
                        remembers = false,
                    ) {
                    AppTabHost(
                        selectedTab = selectedTab,
                        requests = requests,
                        state = state,
                        actions = tabActions,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (isTabletLayout || navStyle != NavBarStyle.CLASSIC) Modifier.hazeSource(state = navBarHazeState) else Modifier)
                            .then(if (navStyle == NavBarStyle.ADAPTIVE) Modifier.nestedScroll(navBarScrollState.nestedScrollConnection) else Modifier)
                            .padding(innerPadding)
                            .padding(start = sideMenuWidth),
                    )

                // Follows the tab bar's own spacing: the classic bar takes its space through innerPadding.
                CompositionLocalProvider(LocalOboyBottomNavigationOverlayPadding provides tabBarOverlay) {
                    MusicMiniPlayer(
                        Modifier.align(Alignment.BottomCenter)
                            .padding(innerPadding)
                            .padding(start = sideMenuWidth)
                            .padding(bottom = oboySafeBottomPadding(6.dp)),
                    )
                }
                    }
                }

                if (useSideMenu) {
                    if (tv.oboy.app.core.tv.DeviceMode.isTv && sideMenu.isOpen && !freboyRail && !tvInterface) {
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))
                    }
                    val select: (AppScreenTab) -> Unit = { tab ->
                        val samePage = tab == selectedTab
                        onTabSelected(tab)
                        if (tv.oboy.app.core.tv.DeviceMode.usesRemote) {
                            if (samePage) pageFocus.requestFocus()
                            sideMenu.close()
                        }
                    }
                    val menuItems = listOf(
                        tv.oboy.app.core.tv.SideMenuItem(stringResource(Res.string.compose_nav_home), selectedTab == AppScreenTab.Home, { select(AppScreenTab.Home) }, icon = Icons.Filled.Home),
                        tv.oboy.app.core.tv.SideMenuItem("Live TV", selectedTab == AppScreenTab.LiveTv, { select(AppScreenTab.LiveTv) }, icon = Icons.Filled.LiveTv),
                        tv.oboy.app.core.tv.SideMenuItem(stringResource(Res.string.compose_nav_music), selectedTab == AppScreenTab.Music, { select(AppScreenTab.Music) }, drawable = Res.drawable.sidebar_music),
                        // The side menu has room for both, and a remote reaches Search most easily here.
                        tv.oboy.app.core.tv.SideMenuItem(stringResource(Res.string.compose_nav_search), selectedTab == AppScreenTab.Search, { select(AppScreenTab.Search) }, drawable = Res.drawable.sidebar_search),
                        tv.oboy.app.core.tv.SideMenuItem(stringResource(Res.string.compose_nav_library), selectedTab == AppScreenTab.Library, { select(AppScreenTab.Library) }, drawable = Res.drawable.sidebar_library),
                    )
                    // The way back to the music from anywhere: the bar below the page is far away with a remote.
                    val nowPlaying = if (tv.oboy.app.core.tv.DeviceMode.usesRemote && musicOn) {
                        listOf(
                            tv.oboy.app.core.tv.SideMenuItem(
                                "Now playing", false,
                                {
                                    tv.oboy.app.features.music.MusicUi.openPlayer()
                                    sideMenu.close()
                                },
                                icon = androidx.compose.material.icons.Icons.Filled.PlayCircle,
                            ),
                        )
                    } else {
                        emptyList()
                    }
                    val railItems = nowPlaying + if (freboyRail) {
                        menuItems + tv.oboy.app.core.tv.SideMenuItem(
                            "Sports", false, { tv.oboy.app.features.sports.SportsOverlay.open() },
                            icon = androidx.compose.material.icons.Icons.Filled.EmojiEvents,
                        )
                    } else {
                        menuItems
                    }
                    val footerItems = listOf(
                        tv.oboy.app.core.tv.SideMenuItem(stringResource(Res.string.compose_nav_profile), selectedTab == AppScreenTab.Settings, { select(AppScreenTab.Settings) }, icon = androidx.compose.material.icons.Icons.Filled.Person),
                    )
                    if (tvInterface) {
                        val profiles by tv.oboy.app.features.profiles.ProfileRepository.state.collectAsStateWithLifecycle()
                        val profileName = profiles.activeProfile?.name.orEmpty().ifBlank { "Profile" }
                        tv.oboy.app.core.tv.TvRail(
                            top = tv.oboy.app.core.tv.SideMenuItem(profileName, false, onAddProfileRequested, letter = profileName.take(1).uppercase()),
                            // Home, Search, then the big pages, as the remote is most often on Home.
                            items = nowPlaying + listOf(
                                menuItems[0], menuItems[3], menuItems[1],
                                tv.oboy.app.core.tv.SideMenuItem(
                                    "Sports", false, { tv.oboy.app.features.sports.SportsOverlay.open(); sideMenu.close() },
                                    icon = androidx.compose.material.icons.Icons.Filled.EmojiEvents,
                                ),
                                menuItems[2], menuItems[4],
                                tv.oboy.app.core.tv.SideMenuItem(
                                    "Settings", selectedTab == AppScreenTab.Settings, { select(AppScreenTab.Settings) },
                                    icon = androidx.compose.material.icons.Icons.Filled.Settings,
                                ),
                            ),
                            bottom = tv.oboy.app.core.tv.SideMenuItem(
                                "Close Oboy TV", false, { sideMenu.close(); onExitClick() },
                                icon = androidx.compose.material.icons.Icons.Filled.PowerSettingsNew,
                            ),
                            pane = sideMenu,
                            onRight = { pageFocus.requestFocus() },
                            modifier = Modifier.align(Alignment.CenterStart),
                        )
                    } else tv.oboy.app.core.tv.OboySideMenu(
                        items = railItems,
                        footer = footerItems,
                        pinned = freboyRail,
                        pane = sideMenu,
                        onRight = { pageFocus.requestFocus() },
                        modifier = Modifier.align(Alignment.CenterStart),
                    )
                }

                if (!useSideMenu && isTabletLayout && !useNativeBottomTabs) {
                    val tabletNavBarScrollState = remember { OboyNavBarScrollState().apply { collapse() } }
                    FloatingNavigationBar(
                        modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 416.dp),
                        scrollState = tabletNavBarScrollState,
                        hazeState = navBarHazeState,
                        contentPadding = PaddingValues(
                            top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 10.dp,
                            bottom = 8.dp,
                        ),
                        compactSize = true,
                        items = floatingNavigationItems,
                        glowEnabled = navBarGlowEnabled,
                    )
                }

                if (!useSideMenu && !isTabletLayout && !useNativeBottomTabs && navStyle != NavBarStyle.CLASSIC) {
                    when (navStyle) {
                        NavBarStyle.EXPANDED -> navBarScrollState.expand()
                        NavBarStyle.COMPACT -> navBarScrollState.collapse()
                        else -> {}
                    }
                    FloatingNavigationBar(
                        modifier = Modifier.align(Alignment.BottomCenter),
                        scrollState = navBarScrollState,
                        hazeState = navBarHazeState,
                        items = floatingNavigationItems,
                        glowEnabled = navBarGlowEnabled,
                    )
                }
            }
        }
    }
}
