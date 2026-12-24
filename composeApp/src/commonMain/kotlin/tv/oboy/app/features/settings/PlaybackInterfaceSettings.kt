package tv.oboy.app.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import tv.oboy.app.core.ui.DialogButton
import tv.oboy.app.core.ui.DialogButtons
import tv.oboy.app.core.ui.DialogOption
import tv.oboy.app.core.ui.DialogSurface
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import tv.oboy.app.features.player.PlayerSettingsRepository
import tv.oboy.app.features.player.formatPlaybackSpeedLabel
import oboy.composeapp.generated.resources.*
import org.jetbrains.compose.resources.stringResource
import tv.oboy.app.features.player.PlayerSettingsUiState

@Composable
internal fun PlaybackInterfaceSettings(
    isTablet: Boolean,
    settings: PlayerSettingsUiState,
) {
    var showHoldToSpeedValueDialog by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(if (isTablet) 18.dp else 12.dp)) {
        SettingsSection(
            title = stringResource(Res.string.settings_playback_page_interface),
            isTablet = isTablet,
        ) {
            SettingsGroup(isTablet = isTablet) {
                val savedStyle by tv.oboy.app.features.player.PlayerStyleSettings.style.collectAsState()
                val classic = tv.oboy.app.features.player.PlayerStyleSettings.resolve(savedStyle) == tv.oboy.app.features.player.PlayerStyle.CLASSIC
                val choice = when {
                    classic -> 0
                    !settings.useLegacyPlayerLayout -> 1
                    else -> 2
                }
                SettingsChipRow(
                    title = "Player controls",
                    description = when (choice) {
                        0 -> "Classic player controls: a row of round buttons, a volume slider and a clock. " +
                            "Keys: Space play/pause, arrows seek and volume, M mute, F full screen, H shortcut list."
                        1 -> "Modern player controls: big play buttons in the middle and a timeline with actions below."
                        else -> "Modern player controls, earlier version: the timeline and buttons sit together at the bottom."
                    },
                    isTablet = isTablet,
                ) {
                    listOf("Classic", "Modern", "Modern (earlier)").forEachIndexed { index, label ->
                        tv.oboy.app.core.ui.controls.FilterChip(
                            selected = choice == index,
                            onClick = {
                                tv.oboy.app.features.player.PlayerStyleSettings.set(
                                    if (index == 0) tv.oboy.app.features.player.PlayerStyle.CLASSIC else tv.oboy.app.features.player.PlayerStyle.MODERN,
                                )
                                if (index != 0) PlayerSettingsRepository.setUseLegacyPlayerLayout(index == 2)
                            },
                            label = { Text(label) },
                        )
                    }
                }
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_show_loading_overlay),
                    description = stringResource(Res.string.settings_playback_show_loading_overlay_description),
                    checked = settings.showLoadingOverlay,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setShowLoadingOverlay,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.playback_show_loading_status),
                    description = stringResource(Res.string.playback_show_loading_status_sub),
                    checked = settings.showPlayerLoadingStatus,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setShowPlayerLoadingStatus,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_pause_overlay),
                    description = stringResource(Res.string.settings_playback_pause_overlay_description),
                    checked = settings.pauseOverlayEnabled,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setPauseOverlayEnabled,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_parental_guide),
                    description = stringResource(Res.string.settings_playback_parental_guide_description),
                    checked = settings.showParentalGuide,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setShowParentalGuide,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_touch_gestures),
                    description = stringResource(Res.string.settings_playback_touch_gestures_description),
                    checked = settings.touchGesturesEnabled,
                    enabled = !settings.externalPlayerEnabled,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setTouchGesturesEnabled,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_remember_brightness),
                    description = stringResource(Res.string.settings_playback_remember_brightness_description),
                    checked = settings.rememberBrightness,
                    enabled = !settings.externalPlayerEnabled,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setRememberBrightness,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_hold_to_speed),
                    description = stringResource(Res.string.settings_playback_hold_to_speed_description),
                    checked = settings.holdToSpeedEnabled,
                    enabled = !settings.externalPlayerEnabled,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setHoldToSpeedEnabled,
                )
                if (settings.holdToSpeedEnabled && !settings.externalPlayerEnabled) {
                    SettingsGroupDivider(isTablet = isTablet)
                    SettingsNavigationRow(
                        title = stringResource(Res.string.settings_playback_hold_speed),
                        description = formatPlaybackSpeedLabel(settings.holdToSpeedValue),
                        isTablet = isTablet,
                        onClick = { showHoldToSpeedValueDialog = true },
                    )
                }
                // Chapters work on every engine: ExoPlayer and libmpv on Android, mpv on iOS.
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_exo_chapters),
                    description = stringResource(Res.string.settings_playback_exo_chapters_description),
                    checked = settings.androidExoChaptersEnabled,
                    enabled = !settings.externalPlayerEnabled,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setAndroidExoChaptersEnabled,
                )
                SettingsGroupDivider(isTablet = isTablet)
                SettingsSwitchRow(
                    title = stringResource(Res.string.settings_playback_chapter_title),
                    description = stringResource(Res.string.settings_playback_chapter_title_description),
                    checked = settings.chapterTitleEnabled,
                    enabled = !settings.externalPlayerEnabled && settings.androidExoChaptersEnabled,
                    isTablet = isTablet,
                    onCheckedChange = PlayerSettingsRepository::setChapterTitleEnabled,
                )
            }
        }
    }

    if (showHoldToSpeedValueDialog) {
        HoldToSpeedValueDialog(
            selectedSpeed = settings.holdToSpeedValue,
            onSpeedSelected = { speed ->
                PlayerSettingsRepository.setHoldToSpeedValue(speed)
                showHoldToSpeedValueDialog = false
            },
            onDismiss = { showHoldToSpeedValueDialog = false },
        )
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun HoldToSpeedValueDialog(
    selectedSpeed: Float,
    onSpeedSelected: (Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = listOf(1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f)

    DialogSurface(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.settings_playback_hold_speed),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { speed ->
                val isSelected = speed == selectedSpeed
                DialogOption(
                    text = formatPlaybackSpeedLabel(speed),
                    selected = isSelected,
                    onClick = { onSpeedSelected(speed) },
                )
            }
        }

        DialogButtons {
            DialogButton(
                text = stringResource(Res.string.action_done),
                onClick = onDismiss,
            )
        }
    }
}
