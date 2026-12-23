package tv.oboy.app.features.settings

import tv.oboy.app.core.build.AppFeaturePolicy
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tv.oboy.app.core.ui.OboyScreen
import tv.oboy.app.core.ui.OboyScreenHeader
import tv.oboy.app.features.addons.AddonRepository
import tv.oboy.app.features.addons.rememberAddonListRows
import tv.oboy.app.features.addons.enabledAddons
import tv.oboy.app.features.addons.firstEnabledManifestError
import tv.oboy.app.features.addons.hasPendingEnabledManifests
import tv.oboy.app.features.addons.isWaitingForFirstEnabledManifest
import tv.oboy.app.features.collection.CollectionRepository
import tv.oboy.app.features.details.MetaScreenSettingsRepository
import tv.oboy.app.features.plugins.PluginRepository
import tv.oboy.app.features.home.HomeCatalogSettingsRepository
import tv.oboy.app.features.home.buildAddonCatalogRefreshSignature
import tv.oboy.app.features.watchprogress.ContinueWatchingPreferencesRepository
import oboy.composeapp.generated.resources.Res
import oboy.composeapp.generated.resources.compose_settings_page_account
import oboy.composeapp.generated.resources.compose_settings_page_addons
import oboy.composeapp.generated.resources.compose_settings_page_catalogs
import oboy.composeapp.generated.resources.compose_settings_page_continue_watching
import oboy.composeapp.generated.resources.compose_settings_page_homescreen
import oboy.composeapp.generated.resources.compose_settings_page_meta_screen
import oboy.composeapp.generated.resources.compose_settings_page_plugins
import org.jetbrains.compose.resources.stringResource

@Composable
fun HomescreenSettingsScreen(
    onBack: () -> Unit,
) {
    SyncHomeCatalogSettings()
    val homescreenSettingsUiState by HomeCatalogSettingsRepository.uiState.collectAsStateWithLifecycle()

    OboyScreen(
        modifier = Modifier.fillMaxSize(),
    ) {
        stickyHeader {
            OboyScreenHeader(
                title = stringResource(Res.string.compose_settings_page_homescreen),
                onBack = onBack,
            )
        }
        homescreenSettingsContent(
            isTablet = false,
            heroEnabled = homescreenSettingsUiState.heroEnabled,
            showCatalogType = homescreenSettingsUiState.showCatalogType,
            hideUnreleasedContent = homescreenSettingsUiState.hideUnreleasedContent,
            items = homescreenSettingsUiState.items,
        )
    }
}

@Composable
fun CatalogsSettingsScreen(
    onBack: () -> Unit,
) {
    SyncHomeCatalogSettings()
    val addonsUiState by AddonRepository.uiState.collectAsStateWithLifecycle()
    val homescreenSettingsUiState by HomeCatalogSettingsRepository.uiState.collectAsStateWithLifecycle()

    OboyScreen(
        modifier = Modifier.fillMaxSize(),
        onReorder = ::moveSettingsListRow,
    ) {
        stickyHeader {
            OboyScreenHeader(
                title = stringResource(Res.string.compose_settings_page_catalogs),
                onBack = onBack,
            )
        }
        catalogsSettingsContent(
            isTablet = false,
            followAddonsOrder = homescreenSettingsUiState.followAddonsOrder,
            items = homescreenSettingsUiState.items,
            isCatalogLoading = addonsUiState.addons.hasPendingEnabledManifests(),
            catalogErrorMessage = addonsUiState.addons.firstEnabledManifestError(),
        )
    }
}

@Composable
private fun SyncHomeCatalogSettings() {
    val addonsUiState by AddonRepository.uiState.collectAsStateWithLifecycle()
    val homescreenCatalogRefreshKey = remember(addonsUiState.addons) {
        buildAddonCatalogRefreshSignature(addonsUiState.addons)
    }
    remember { HomeCatalogSettingsRepository.snapshot() }
    val collections by CollectionRepository.collections.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        AddonRepository.initialize()
        CollectionRepository.initialize()
    }

    LaunchedEffect(homescreenCatalogRefreshKey) {
        val enabledAddons = addonsUiState.addons.enabledAddons()
        if (!enabledAddons.isWaitingForFirstEnabledManifest()) {
            HomeCatalogSettingsRepository.syncCatalogs(enabledAddons)
        }
    }

    LaunchedEffect(collections) {
        HomeCatalogSettingsRepository.syncCollections(collections)
    }
}

@Composable
fun MetaScreenSettingsScreen(
    onBack: () -> Unit,
) {
    val metaScreenSettingsUiState by remember {
        MetaScreenSettingsRepository.ensureLoaded()
        MetaScreenSettingsRepository.uiState
    }.collectAsStateWithLifecycle()

    OboyScreen(
        modifier = Modifier.fillMaxSize(),
    ) {
        stickyHeader {
            OboyScreenHeader(
                title = stringResource(Res.string.compose_settings_page_meta_screen),
                onBack = onBack,
            )
        }
        metaScreenSettingsContent(
            isTablet = false,
            uiState = metaScreenSettingsUiState,
        )
    }
}

@Composable
fun ContinueWatchingSettingsScreen(
    onBack: () -> Unit,
) {
    val continueWatchingPreferencesUiState by remember {
        ContinueWatchingPreferencesRepository.ensureLoaded()
        ContinueWatchingPreferencesRepository.uiState
    }.collectAsStateWithLifecycle()

    OboyScreen(
        modifier = Modifier.fillMaxSize(),
    ) {
        stickyHeader {
            OboyScreenHeader(
                title = stringResource(Res.string.compose_settings_page_continue_watching),
                onBack = onBack,
            )
        }
        continueWatchingSettingsContent(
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
    }
}

@Composable
fun AddonsSettingsScreen(
    onBack: () -> Unit,
) {
    val addonListRows = rememberAddonListRows()

    OboyScreen(
        modifier = Modifier.fillMaxSize(),
        onReorder = ::moveSettingsListRow,
    ) {
        stickyHeader {
            OboyScreenHeader(
                title = stringResource(Res.string.compose_settings_page_addons),
                onBack = onBack,
            )
        }
        addonsSettingsContent(addonListRows)
    }
}

@Composable
fun PluginsSettingsScreen(
    onBack: () -> Unit,
) {
    if (!AppFeaturePolicy.pluginsEnabled) {
        AddonsSettingsScreen(onBack = onBack)
        return
    }

    LaunchedEffect(Unit) {
        PluginRepository.initialize()
    }

    OboyScreen(
        modifier = Modifier.fillMaxSize(),
    ) {
        stickyHeader {
            OboyScreenHeader(
                title = stringResource(Res.string.compose_settings_page_plugins),
                onBack = onBack,
            )
        }
        pluginsSettingsContent()
    }
}

@Composable
fun AccountSettingsScreen(
    onBack: () -> Unit,
) {
    OboyScreen(
        modifier = Modifier.fillMaxSize(),
    ) {
        stickyHeader {
            OboyScreenHeader(
                title = stringResource(Res.string.compose_settings_page_account),
                onBack = onBack,
            )
        }
        accountSettingsContent(
            isTablet = false,
        )
    }
}
