package tv.oboy.app.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Extension
import tv.oboy.app.core.ui.controls.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import tv.oboy.app.core.ui.OboyToastController
import tv.oboy.app.core.ui.SourcePriorityList
import tv.oboy.app.core.ui.SourcePriorityRow
import tv.oboy.app.core.ui.movedInOrder
import tv.oboy.app.core.ui.oboy
import tv.oboy.app.features.music.MusicAddons
import tv.oboy.app.features.music.MusicLibrary
import tv.oboy.app.features.music.MusicPreferences
import tv.oboy.app.features.music.MusicQuality
import tv.oboy.app.features.music.MusicSearchSource
import tv.oboy.app.features.music.musicSearchSources
import tv.oboy.app.features.music.withSearchSource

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
        SettingsSection("Addon priority", isTablet) {
            SettingsGroup(isTablet) {
                if (addons.size < 2) {
                    Text(
                        "With two or more music addons, you choose here which one is asked for a song first.",
                        Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.oboy.colors.textMuted,
                    )
                } else {
                    Text(
                        "Every song is asked from number 1 first. If it can't play it, the next one is asked.",
                        Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.oboy.colors.textMuted,
                    )
                    SourcePriorityList(
                        addons.map { SourcePriorityRow(it.url, it.name, "Switched off".takeUnless { _ -> it.enabled }, it.enabled) },
                        onMove = MusicAddons::move, modifier = Modifier.padding(start = 16.dp, end = 8.dp, bottom = 8.dp),
                    )
                    SettingsGroupDivider(isTablet)
                    SettingsSwitchRow(
                        title = "Always use this order",
                        description = "Off plays a song you found in one addon from that addon first",
                        checked = settings.strictAddonOrder, isTablet = isTablet,
                    ) { on -> MusicPreferences.update { it.copy(strictAddonOrder = on) } }
                }
            }
        }
        val sources = musicSearchSources(addons.filter { it.enabled }, settings)
        if (sources.size > 1) SettingsSection("Search order", isTablet) {
            SettingsGroup(isTablet) {
                Text(
                    "Results from number 1 are shown first. Switch one off to leave it out when you search everything.",
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.oboy.colors.textMuted,
                )
                SourcePriorityList(
                    sources.map { SourcePriorityRow(it.key, it.name, enabled = it.included) },
                    onMove = { key, by ->
                        MusicPreferences.update { it.copy(searchOrder = movedInOrder(sources.map(MusicSearchSource::key), key, by)) }
                    },
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                    onToggle = { key, on -> MusicPreferences.update { it.withSearchSource(key, on) } },
                )
            }
        }
        SettingsSection("Playback", isTablet) {
            SettingsGroup(isTablet) {
                SettingsChipRow(
                    title = "Sound quality",
                    description = when (settings.quality) {
                        MusicQuality.BEST -> "Plays lossless when an addon has it, and the next best quality when it doesn't"
                        MusicQuality.LOSSLESS_ONLY -> "Skips songs that your addons only have in a lower quality"
                        MusicQuality.HIGH -> "Good sound with less data than lossless"
                        MusicQuality.DATA_SAVER -> "Uses the least data"
                    } + ". An addon with its own quality picked on the Addons page keeps that.",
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
        SettingsSection("Lyrics", isTablet) {
            SettingsGroup(isTablet) {
                SettingsSwitchRow(
                    title = "Word by word",
                    description = "Lights up each word as it is sung, for songs that have that timing. Other songs follow line by line. " +
                        "Lyrics are looked up on LRCLIB and Unison when you open them or download a song.",
                    checked = settings.lyricsWordByWord, isTablet = isTablet,
                ) { on -> MusicPreferences.update { it.copy(lyricsWordByWord = on) } }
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
