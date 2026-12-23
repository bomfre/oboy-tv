package tv.oboy.app.features.settings

import androidx.compose.runtime.Composable
import tv.oboy.app.core.ui.Chip
import tv.oboy.app.features.details.EpisodeRatingsVisibility
import tv.oboy.app.features.details.MetaScreenSettingsRepository
import tv.oboy.app.features.details.MetaScreenSettingsUiState
import oboy.composeapp.generated.resources.Res
import oboy.composeapp.generated.resources.layout_episode_ratings
import oboy.composeapp.generated.resources.layout_episode_ratings_sub
import oboy.composeapp.generated.resources.layout_overall_ratings
import oboy.composeapp.generated.resources.layout_overall_ratings_sub_off
import oboy.composeapp.generated.resources.layout_overall_ratings_sub_on
import oboy.composeapp.generated.resources.layout_ratings_hide
import oboy.composeapp.generated.resources.layout_ratings_hide_unwatched
import oboy.composeapp.generated.resources.layout_ratings_show
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun RatingsSettings(
    isTablet: Boolean,
    uiState: MetaScreenSettingsUiState,
) {
    SettingsSwitchRow(
        title = stringResource(Res.string.layout_overall_ratings),
        description = stringResource(
            if (uiState.showOverallRatings) Res.string.layout_overall_ratings_sub_on
            else Res.string.layout_overall_ratings_sub_off,
        ),
        checked = uiState.showOverallRatings,
        isTablet = isTablet,
        onCheckedChange = MetaScreenSettingsRepository::setShowOverallRatings,
    )
    SettingsGroupDivider(isTablet = isTablet)
    SettingsChipRow(
        title = stringResource(Res.string.layout_episode_ratings),
        description = stringResource(Res.string.layout_episode_ratings_sub),
        isTablet = isTablet,
    ) {
        EpisodeRatingsVisibility.entries.forEach { visibility ->
            Chip(
                label = stringResource(
                    when (visibility) {
                        EpisodeRatingsVisibility.SHOW_ALL -> Res.string.layout_ratings_show
                        EpisodeRatingsVisibility.HIDE_EPISODES -> Res.string.layout_ratings_hide
                        EpisodeRatingsVisibility.HIDE_UNWATCHED_EPISODES -> Res.string.layout_ratings_hide_unwatched
                    },
                ),
                selected = uiState.episodeRatingsVisibility == visibility,
                onClick = { MetaScreenSettingsRepository.setEpisodeRatingsVisibility(visibility) },
            )
        }
    }
}
