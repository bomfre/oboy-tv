package tv.oboy.app.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import tv.oboy.app.core.ui.controls.RadioButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import tv.oboy.app.core.ui.controls.Checkbox
import tv.oboy.app.core.ui.controls.FilterChip
import androidx.compose.material3.MaterialTheme
import tv.oboy.app.core.ui.controls.OutlinedButton
import tv.oboy.app.core.ui.controls.OutlinedTextField
import tv.oboy.app.core.ui.controls.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import tv.oboy.app.features.iptv.IptvNames
import tv.oboy.app.features.iptv.IptvSearch
import tv.oboy.app.features.iptv.LiveTvRepository
import tv.oboy.app.features.notifications.EpisodeReleaseNotificationPlatform
import tv.oboy.app.features.sports.LeaguesSheet
import tv.oboy.app.features.sports.SportsOverlay
import tv.oboy.app.features.sports.SportsRepository

internal fun LazyListScope.sportsSettingsContent() {
    item(key = "sports_settings") { SportsSettingsBody() }
}

@Composable
private fun SportsSettingsBody() {
    val settings by SportsRepository.settings.collectAsState()
    val scope = rememberCoroutineScope()
    var showLeagues by remember { mutableStateOf(false) }
    var pickChannels by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel("WHAT YOU FOLLOW")
        OutlinedButton(onClick = { showLeagues = true }) {
            Text("Sports and competitions (${settings.enabledLeagues.size})")
        }
        OutlinedButton(onClick = { SportsOverlay.open(SportsOverlay.Page.TEAMS) }) {
            Text("Following (${settings.teams.size})")
        }

        SectionLabel("SPORTS CHANNELS")
        ToggleRow(
            title = "Find sports channels automatically",
            text = if (settings.sportsChannelKeys == null) "Channels in sports categories of your playlists"
            else "Only the ${settings.sportsChannelKeys!!.size} channels you picked",
            checked = settings.sportsChannelKeys == null,
        ) { auto ->
            SportsRepository.updateSettings {
                it.copy(sportsChannelKeys = if (auto) null else SportsRepository.sportsChannels().map { c -> c.key.ifEmpty { c.id } })
            }
            if (!auto) pickChannels = true
        }
        if (settings.sportsChannelKeys != null) {
            OutlinedButton(onClick = { pickChannels = !pickChannels }) { Text(if (pickChannels) "Done choosing" else "Choose channels") }
            if (pickChannels) ChannelPicker(settings.sportsChannelKeys!!)
        }

        SectionLabel("ALERTS")
        ToggleRow(
            title = "Alert before followed games",
            text = "A pop-up with a Watch button, and a phone notification, before kick-off",
            checked = settings.alertBeforeGames,
        ) { on ->
            SportsRepository.updateSettings { it.copy(alertBeforeGames = on) }
            if (on) scope.launch { runCatching { EpisodeReleaseNotificationPlatform.requestAuthorization() } }
        }
        if (settings.alertBeforeGames) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15, 30, 60).forEach { m ->
                    FilterChip(
                        selected = settings.alertMinutes == m,
                        onClick = { SportsRepository.updateSettings { it.copy(alertMinutes = m) } },
                        label = { Text("$m min") },
                    )
                }
            }
        }
        ToggleRow("Score pop-ups", "A card and a notification when a followed team scores", settings.scorePopups) { on ->
            SportsRepository.updateSettings { it.copy(scorePopups = on) }
            if (on) scope.launch { runCatching { EpisodeReleaseNotificationPlatform.requestAuthorization() } }
        }
        ToggleRow("Scores over the player", "Your teams' live scores stay in a corner whatever you watch", settings.scoresOverPlayer) { on ->
            SportsRepository.updateSettings { it.copy(scoresOverPlayer = on) }
        }
        ToggleRow("Hide scores", "No spoilers: results stay hidden until you choose to see them", settings.hideScores) { on ->
            SportsRepository.updateSettings { it.copy(hideScores = on) }
        }
        SectionLabel("Event cards")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CardStyleOption(
                title = "Classic", text = "Classic is the smaller card.", big = false,
                selected = !settings.bigCards, modifier = Modifier.weight(1f),
            ) { SportsRepository.updateSettings { it.copy(cardStyle = "classic") } }
            CardStyleOption(
                title = "Big", text = "Big cards show both teams in their colours with their crests.", big = true,
                selected = settings.bigCards, modifier = Modifier.weight(1f),
            ) { SportsRepository.updateSettings { it.copy(cardStyle = "big") } }
        }
        SectionLabel("Team colours")
        Text(
            "How strongly big cards are painted in the teams' colours.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("off" to "Off", "subtle" to "Subtle", "full" to "Full").forEach { (key, label) ->
                FilterChip(
                    selected = settings.teamColours == key,
                    onClick = { SportsRepository.updateSettings { it.copy(teamColours = key) } },
                    label = { Text(label) },
                )
            }
        }
        Text(
            "Alerts and pop-ups follow the teams under Following. Home layout (sports first or films first) is in Settings > Layout > Home.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (showLeagues) LeaguesSheet(settings, onDismiss = { showLeagues = false })
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun ToggleRow(title: String, text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .clickable { onChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ChannelPicker(chosen: List<String>) {
    var query by remember { mutableStateOf("") }
    val all = remember { LiveTvRepository.allChannels() }
    val chosenSet = chosen.toSet()
    val folded = IptvSearch.fold(query)
    val shown = remember(query, all.size) {
        if (folded.isBlank()) all.filter { (it.key.ifEmpty { it.id }) in chosenSet }.take(200)
        else all.filter { IptvSearch.fold(it.name).contains(folded) }.take(200)
    }
    OutlinedTextField(query, { query = it }, label = { Text("Search your channels") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    if (all.isEmpty()) {
        Text("Your channels are still loading, or no playlist is added yet.", style = MaterialTheme.typography.bodySmall)
    }
    for (ch in shown) {
        val key = ch.key.ifEmpty { ch.id }
        val on = key in chosenSet
        Row(
            Modifier.fillMaxWidth().clickable {
                SportsRepository.updateSettings { s ->
                    val now = s.sportsChannelKeys.orEmpty()
                    s.copy(sportsChannelKeys = if (on) now - key else now + key)
                }
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = on, onCheckedChange = null)
            Column(Modifier.weight(1f)) {
                Text(ch.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(IptvNames.cleanCategory(ch.group), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

@Composable
private fun CardStyleOption(
    title: String,
    text: String,
    big: Boolean,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        modifier.clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .border(2.dp, if (selected) accent else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // A small picture of the card style.
        Row(
            Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(10.dp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (big) {
                Box(Modifier.weight(1f).fillMaxHeight().background(androidx.compose.ui.graphics.Color(0xFFB71C1C)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Shield, null, tint = androidx.compose.ui.graphics.Color.White)
                }
                Box(Modifier.weight(1f).fillMaxHeight().background(androidx.compose.ui.graphics.Color(0xFF1A4FD8)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Shield, null, tint = androidx.compose.ui.graphics.Color.White)
                }
            } else {
                Column(
                    Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.10f)).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                ) {
                    repeat(2) { i ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(12.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.5f)))
                            Spacer(Modifier.width(6.dp))
                            Box(Modifier.width(if (i == 0) 70.dp else 52.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.5f)))
                        }
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = selected, onClick = onClick)
            Text(title, style = MaterialTheme.typography.titleSmall)
        }
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
