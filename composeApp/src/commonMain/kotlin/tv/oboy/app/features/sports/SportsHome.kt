package tv.oboy.app.features.sports

import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.ExpandLess
import tv.oboy.app.core.ui.controls.IconButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EmojiEvents
import tv.oboy.app.core.ui.controls.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import tv.oboy.app.core.ui.controls.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * The sports block of Home: Follow your teams, All sports, your teams' games, and today's live
 * scores. With the Sports style it sits under the top banner; with Regular it comes after the rows.
 */
@Composable
fun SportsHomeSection(modifier: Modifier = Modifier) {
    val settings by SportsRepository.settings.collectAsState()
    val followed by SportsRepository.followed.collectAsState()
    val day by SportsRepository.day.collectAsState()
    var opened by remember { mutableStateOf<SportEvent?>(null) }
    var expanded by remember { mutableStateOf(tv.oboy.app.features.servers.ServerStorage.read("sports.home.expanded") != "0") }
    fun toggleExpanded() {
        expanded = !expanded
        tv.oboy.app.features.servers.ServerStorage.write("sports.home.expanded", if (expanded) "1" else "0")
    }
    LaunchedEffect(Unit) {
        SportsRepository.loadDay(0)
        SportsRepository.refreshFollowed()
    }
    val myLive = followed.filter { it.state == MatchState.LIVE }
    val myNext = followed.filter { it.state == MatchState.PRE }.sortedBy { it.startSec }.take(10)
    val myResults = followed.filter { it.state == MatchState.POST }.sortedByDescending { it.startSec }.take(10)
    val todayAll = if (day.offset == 0) day.events.filter { it.state != MatchState.POST } else emptyList()
    val liveCount = todayAll.count { it.state == MatchState.LIVE }
    // The swipeable card: your teams' live games first, then other live games; when nothing is live, your next games.
    val featured = (myLive + todayAll.filter { it.state == MatchState.LIVE })
        .distinctBy { it.key }
        .ifEmpty { (myNext.take(3) + todayAll).distinctBy { it.key }.take(5) }
        .take(10)
    val featuredKeys = featured.map { it.key }.toSet()
    val today = todayAll.filter { it.key !in featuredKeys && !settings.followsEvent(it) }.take(12)
        .ifEmpty { if (day.offset == 0) day.events.filter { it.state == MatchState.POST }.take(12) else emptyList() }

    Column(modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.EmojiEvents, null, Modifier.size(20.dp), tint = SportsAccent)
            Spacer(Modifier.width(8.dp))
            Text("Sports", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            AssistChip(onClick = { SportsOverlay.open() }, label = { Text(if (liveCount > 0) "All sports · $liveCount live" else "All sports") })
            IconButton(onClick = ::toggleExpanded) {
                Icon(
                    if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    if (expanded) "Show less" else "Show all games",
                )
            }
        }
        if (!expanded) {
            // Folded: just the game that matters most now, your live game or your next one.
            val one = myLive.firstOrNull() ?: myNext.firstOrNull() ?: featured.firstOrNull()
            if (one != null) {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    SportsCardFor(settings, one) { opened = one }
                    Spacer(Modifier.width(12.dp))
                    TextButton(onClick = ::toggleExpanded) { Text("More games") }
                }
            } else if (settings.teams.isEmpty()) {
                FollowTeamsCard(0, Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) { SportsOverlay.open(SportsOverlay.Page.TEAMS) }
            }
            opened?.let { e -> EventSheet(e, settings.hideScores, onDismiss = { opened = null }) }
            return@Column
        }
        if (featured.isNotEmpty()) {
            LiveMatchPager(featured, settings.hideScores, Modifier.padding(top = 10.dp)) { opened = it }
        }
        if (settings.teams.isEmpty()) {
            FollowTeamsCard(0, Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) { SportsOverlay.open(SportsOverlay.Page.TEAMS) }
        } else {
            val next = myNext.filter { it.key !in featuredKeys }
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Your teams · coming up", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = { SportsOverlay.open(SportsOverlay.Page.TEAMS) }) { Text("Edit") }
            }
            if (next.isEmpty() && myResults.isEmpty()) {
                Text(
                    if (followed.isEmpty()) "Loading your teams' games…" else "No more games coming up for your teams.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            if (next.isNotEmpty()) {
                tv.oboy.app.core.ui.OboyLazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(next, key = { "n" + it.key }) { e -> SportsCardFor(settings, e) { opened = e } }
                }
            }
            if (myResults.isNotEmpty()) {
                Text("Your teams · results", style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 6.dp))
                tv.oboy.app.core.ui.OboyLazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(myResults, key = { "r" + it.key }) { e -> SportsCardFor(settings, e) { opened = e } }
                }
            }
        }
        if (today.isNotEmpty()) {
            Text(if (today.all { it.state == MatchState.POST }) "Today's results" else if (liveCount > featured.size) "More live and today" else "Today's games", style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 6.dp))
            tv.oboy.app.core.ui.OboyLazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(today, key = { "t" + it.key }) { e -> SportsCardFor(settings, e) { opened = e } }
            }
        }
    }
    opened?.let { e -> EventSheet(e, settings.hideScores, onDismiss = { opened = null }) }
}

/** The card for a game in the user's chosen style (Settings > Sports > Event cards). */
@androidx.compose.runtime.Composable
internal fun SportsCardFor(settings: SportsSettings, e: SportEvent, onClick: () -> Unit) {
    if (settings.bigCards) GameCard(e, settings.hideScores, 0, onClick) else EventCard(e, settings.hideScores, onClick)
}
