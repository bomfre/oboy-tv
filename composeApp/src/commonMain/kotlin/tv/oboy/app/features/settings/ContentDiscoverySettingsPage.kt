package tv.oboy.app.features.settings

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import tv.oboy.app.core.build.AppFeaturePolicy
import tv.oboy.app.features.search.SearchHistoryRepository
import oboy.composeapp.generated.resources.Res
import oboy.composeapp.generated.resources.collections_header
import oboy.composeapp.generated.resources.compose_settings_page_addons
import oboy.composeapp.generated.resources.compose_settings_page_catalogs
import oboy.composeapp.generated.resources.compose_settings_page_media_servers
import oboy.composeapp.generated.resources.compose_settings_page_plugins
import oboy.composeapp.generated.resources.settings_content_discovery_addons_description
import oboy.composeapp.generated.resources.settings_content_discovery_addons_description_appstore
import oboy.composeapp.generated.resources.settings_content_discovery_catalogs_description
import oboy.composeapp.generated.resources.settings_content_discovery_collections_description
import oboy.composeapp.generated.resources.settings_content_discovery_media_servers_description
import oboy.composeapp.generated.resources.settings_content_discovery_plugins_description
import oboy.composeapp.generated.resources.settings_content_discovery_section_home
import oboy.composeapp.generated.resources.settings_content_discovery_section_sources
import oboy.composeapp.generated.resources.settings_content_discovery_section_search
import oboy.composeapp.generated.resources.settings_content_discovery_recent_searches
import oboy.composeapp.generated.resources.settings_content_discovery_recent_searches_description
import org.jetbrains.compose.resources.stringResource

internal fun LazyListScope.contentDiscoveryContent(
    isTablet: Boolean,
    showPluginsEntry: Boolean,
    onAddonsClick: () -> Unit,
    onPluginsClick: () -> Unit,
    onMediaServersClick: () -> Unit,
    onCatalogsClick: () -> Unit,
    onCollectionsClick: () -> Unit,
) {
    item {
        val recentSearchesEnabled by remember {
            SearchHistoryRepository.ensureLoaded()
            SearchHistoryRepository.enabled
        }.collectAsStateWithLifecycle()

        SettingsSection(
            title = stringResource(Res.string.settings_content_discovery_section_search),
            isTablet = isTablet,
        ) {
            SettingsGroup(isTablet = isTablet) {
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_content_discovery_recent_searches),
                    description = stringResource(Res.string.settings_content_discovery_recent_searches_description),
                    checked = recentSearchesEnabled,
                    isTablet = isTablet,
                    onCheckedChange = SearchHistoryRepository::setEnabled,
                )
                var showSources by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                SettingsNavigationRow(
                    title = "Search and addon order",
                    description = "Choose which addons search uses, and the order for search, details and playback sources.",
                    isTablet = isTablet,
                    onClick = { showSources = true },
                )
                if (showSources) {
                    @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
                    tv.oboy.app.core.ui.controls.ModalBottomSheet(
                        onDismissRequest = { showSources = false },
                        sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
                        containerColor = tv.oboy.app.core.ui.oboySheetColor(),
                    ) {
                        tv.oboy.app.features.search.SearchSourceSettings(
                            androidx.compose.ui.Modifier
                                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                                .padding(start = 20.dp, end = 12.dp, bottom = 32.dp),
                        )
                    }
                }
            }
        }
    }

    item {
        SettingsSection(
            title = stringResource(Res.string.settings_content_discovery_section_sources),
            isTablet = isTablet,
        ) {
            SettingsGroup(isTablet = isTablet) {
                SettingsNavigationRow(
                    title = stringResource(Res.string.compose_settings_page_addons),
                    description = stringResource(
                        if (AppFeaturePolicy.personalMediaAddonCopyEnabled) {
                            Res.string.settings_content_discovery_addons_description_appstore
                        } else {
                            Res.string.settings_content_discovery_addons_description
                        },
                    ),
                    isTablet = isTablet,
                    onClick = onAddonsClick,
                )
                SettingsNavigationRow(
                    title = stringResource(Res.string.compose_settings_page_media_servers),
                    description = stringResource(Res.string.settings_content_discovery_media_servers_description),
                    isTablet = isTablet,
                    onClick = onMediaServersClick,
                )
                if (showPluginsEntry) {
                    SettingsNavigationRow(
                        title = stringResource(Res.string.compose_settings_page_plugins),
                        description = stringResource(Res.string.settings_content_discovery_plugins_description),
                        isTablet = isTablet,
                        onClick = onPluginsClick,
                    )
                }
            }
        }
    }

    item {
        SettingsSection(
            title = stringResource(Res.string.settings_content_discovery_section_home),
            isTablet = isTablet,
        ) {
            SettingsGroup(isTablet = isTablet) {
                SettingsNavigationRow(
                    title = stringResource(Res.string.compose_settings_page_catalogs),
                    description = stringResource(Res.string.settings_content_discovery_catalogs_description),
                    isTablet = isTablet,
                    onClick = onCatalogsClick,
                )
                SettingsNavigationRow(
                    title = stringResource(Res.string.collections_header),
                    description = stringResource(Res.string.settings_content_discovery_collections_description),
                    isTablet = isTablet,
                    onClick = onCollectionsClick,
                )
            }
        }
    }
}
