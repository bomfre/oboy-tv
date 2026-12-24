package tv.oboy.app.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import tv.oboy.app.core.ui.OboyToastController
import tv.oboy.app.features.music.MusicAddons
import tv.oboy.app.features.music.MusicLibrary
import tv.oboy.app.features.music.MusicPreferences
import tv.oboy.app.features.music.MusicQuality

internal fun LazyListScope.musicSettingsContent(isTablet: Boolean, onAddonsClick: () -> Unit) {
    item(key = "music_settings") { MusicSettingsBody(isTablet, onAddonsClick) }
}

@Composable
private fun MusicSettingsBody(isTablet: Boolean, onAddonsClick: () -> Unit) {
    val settings by MusicPreferences.settings.collectAsState()
    val addons by MusicAddons.addons.collectAsState()
    val library by MusicLibrary.state.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        SettingsSection("Where music comes from", isTablet) {
            SettingsGroup(isTablet) {
                SettingsNavigationRow(
                    title = "Music addons",
                    description = when (val on = addons.count { it.enabled }) {
                        0 -> "None yet. Add one to play full songs."
                        1 -> "1 addon is on"
                        else -> "$on addons are on"
                    },
                    icon = Icons.Default.Extension, isTablet = isTablet, onClick = onAddonsClick,
                )
                SettingsGroupDivider(isTablet)
                SettingsSwitchRow(
                    title = "Charts and catalogue",
                    description = "Top songs, albums, artists and genres from Deezer's public listing. Off shows only what your addons offer.",
                    checked = settings.showCatalogue, isTablet = isTablet,
                ) { on -> MusicPreferences.update { it.copy(showCatalogue = on) } }
                SettingsGroupDivider(isTablet)
                SettingsSwitchRow(
                    title = "Play samples",
                    description = "Plays a 30-second sample when no addon has the song",
                    checked = settings.playPreviews, isTablet = isTablet,
                ) { on -> MusicPreferences.update { it.copy(playPreviews = on) } }
            }
        }
        SettingsSection("Playback", isTablet) {
            SettingsGroup(isTablet) {
                SettingsChipRow(
                    title = "Sound quality",
                    description = "Asked of every addon set to Automatic. Best uses the most data.",
                    isTablet = isTablet,
                ) {
                    MusicQuality.entries.forEach { q ->
                        FilterChip(settings.quality == q, { MusicPreferences.update { it.copy(quality = q) } }, label = { Text(q.label) })
                    }
                }
                SettingsGroupDivider(isTablet)
                SettingsSwitchRow(
                    title = "Keep playing similar songs",
                    description = "Adds songs like the last one when the queue ends. Needs Charts and catalogue.",
                    checked = settings.autoplaySimilar && settings.showCatalogue, enabled = settings.showCatalogue, isTablet = isTablet,
                ) { on -> MusicPreferences.update { it.copy(autoplaySimilar = on) } }
            }
        }
        SettingsSection("History", isTablet) {
            SettingsGroup(isTablet) {
                SettingsSwitchRow(
                    title = "Remember played songs", description = "Shows Recently played on the Music page",
                    checked = settings.keepHistory, isTablet = isTablet,
                ) { on -> MusicPreferences.update { it.copy(keepHistory = on) } }
                SettingsGroupDivider(isTablet)
                SettingsNavigationRow(
                    title = "Clear recently played", description = "${library.recent.size} songs",
                    icon = Icons.Default.DeleteSweep, enabled = library.recent.isNotEmpty(), isTablet = isTablet,
                    onClick = {
                        MusicLibrary.clearRecent()
                        OboyToastController.show("Recently played is empty")
                    },
                )
            }
        }
    }
}
