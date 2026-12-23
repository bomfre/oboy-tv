package tv.oboy.app.features.settings

import androidx.compose.foundation.lazy.LazyListScope
import oboy.composeapp.generated.resources.compose_settings_page_debrid
import oboy.composeapp.generated.resources.Res
import oboy.composeapp.generated.resources.compose_settings_page_mdblist_ratings
import oboy.composeapp.generated.resources.compose_settings_page_tmdb_enrichment
import oboy.composeapp.generated.resources.settings_integrations_mdblist_description
import oboy.composeapp.generated.resources.settings_integrations_debrid_description
import oboy.composeapp.generated.resources.settings_integrations_section_title
import oboy.composeapp.generated.resources.settings_integrations_tmdb_description
import oboy.composeapp.generated.resources.compose_settings_page_usenet
import oboy.composeapp.generated.resources.settings_integrations_usenet_description
import tv.oboy.app.features.usenet.UsenetRepository
import org.jetbrains.compose.resources.stringResource

internal fun LazyListScope.integrationsContent(
    isTablet: Boolean,
    onTmdbClick: () -> Unit,
    onMdbListClick: () -> Unit,
    onDebridClick: () -> Unit,
    onUsenetClick: () -> Unit,
) {
    item {
        SettingsSection(
            title = stringResource(Res.string.settings_integrations_section_title),
            isTablet = isTablet,
        ) {
            SettingsGroup(isTablet = isTablet) {
                SettingsNavigationRow(
                    title = stringResource(Res.string.compose_settings_page_tmdb_enrichment),
                    description = stringResource(Res.string.settings_integrations_tmdb_description),
                    iconPainter = integrationLogoPainter(IntegrationLogo.Tmdb),
                    isTablet = isTablet,
                    onClick = onTmdbClick,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsNavigationRow(
                    title = stringResource(Res.string.compose_settings_page_mdblist_ratings),
                    description = stringResource(Res.string.settings_integrations_mdblist_description),
                    iconPainter = integrationLogoPainter(IntegrationLogo.MdbList),
                    isTablet = isTablet,
                    onClick = onMdbListClick,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsNavigationRow(
                    title = stringResource(Res.string.compose_settings_page_debrid),
                    description = stringResource(Res.string.settings_integrations_debrid_description),
                    isTablet = isTablet,
                    onClick = onDebridClick,
                )
                // Directly after Debrid, where OboyTV lists it.
                if (UsenetRepository.isSupported) {
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsNavigationRow(
                        title = stringResource(Res.string.compose_settings_page_usenet),
                        description = stringResource(Res.string.settings_integrations_usenet_description),
                        isTablet = isTablet,
                        onClick = onUsenetClick,
                    )
                }
            }
        }
    }
    item(key = "opensubtitles") { OpenSubtitlesSettingsCard() }
    item(key = "ai_translation") { AiTranslationSettingsCard() }
}
