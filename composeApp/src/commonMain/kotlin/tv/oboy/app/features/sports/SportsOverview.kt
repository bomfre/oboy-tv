package tv.oboy.app.features.sports

import tv.oboy.app.core.tv.DeviceMode
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import tv.oboy.app.core.ui.controls.Button
import androidx.compose.material3.ButtonDefaults
import tv.oboy.app.core.ui.controls.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import tv.oboy.app.core.ui.controls.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import tv.oboy.app.features.iptv.LiveChannel
import tv.oboy.app.features.iptv.LiveTvPlayback
import tv.oboy.app.features.multiview.Multiview

/**
 * Sports overview: one featured game, then rows of Live now, Starting soon, sports channels and
 * a row for each sport (football, basketball, ...), all games found in the score service.
 */
internal fun LazyListScope.sportsOverview(
    events: List<SportEvent>,
    settings: SportsSettings,
    sportFilter: Sport?,
    channelsOf: (SportEvent) -> List<LiveChannel>,
    sportsChannels: List<LiveChannel>,
    onOpen: (SportEvent) -> Unit,
) {
    val now = SportsRepository.nowSec()
    val shown = if (sportFilter == null) events else events.filter { it.league.sport == sportFilter }
    val live = shown.filter { it.state == MatchState.LIVE }
        .sortedWith(compareByDescending<SportEvent> { settings.followsEvent(it) }.thenByDescending { channelsOf(it).size })
    val soon = shown.filter { it.state == MatchState.PRE && it.startSec - now in 0..6 * 3600 }.sortedBy { it.startSec }
    val hero = live.firstOrNull() ?: soon.firstOrNull() ?: shown.filter { it.state == MatchState.PRE }.minByOrNull { it.startSec }
    hero?.let { e ->
        item(key = "ov_hero") { HeroGame(e, settings, channelsOf(e), onOpen) }
    }
    if (live.isNotEmpty()) gameRow("ov_live", "Live now", live, settings, channelsOf, onOpen)
    if (soon.isNotEmpty()) gameRow("ov_soon", "Starting soon", soon, settings, channelsOf, onOpen)
    if (sportFilter == null && sportsChannels.isNotEmpty()) {
        item(key = "ov_nets_h") { RowTitle("Sports channels", sportsChannels.size) }
        item(key = "ov_nets") {
            tv.oboy.app.core.ui.OboyLazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(sportsChannels.take(40), key = { "net_" + it.id }) { ch -> ChannelCard(ch) }
            }
        }
    }
    if (sportFilter == null) {
        shown.groupBy { it.league.sport }.toList().sortedByDescending { it.second.size }.forEach { (sport, list) ->
            gameRow("ov_s_${sport.name}", sport.label, orderForRow(list), settings, channelsOf, onOpen)
        }
    } else {
        shown.groupBy { it.leagueName }.forEach { (league, list) ->
            gameRow("ov_l_$league", league, orderForRow(list), settings, channelsOf, onOpen)
        }
    }
}

private fun orderForRow(list: List<SportEvent>): List<SportEvent> =
    list.sortedWith(compareBy<SportEvent> { when (it.state) { MatchState.LIVE -> 0; MatchState.PRE -> 1; MatchState.POST -> 2 } }.thenBy { it.startSec })

private fun LazyListScope.gameRow(
    key: String,
    title: String,
    list: List<SportEvent>,
    settings: SportsSettings,
    channelsOf: (SportEvent) -> List<LiveChannel>,
    onOpen: (SportEvent) -> Unit,
) {
    item(key = key + "_h") { RowTitle(title, list.size) }
    item(key = key) {
        tv.oboy.app.core.ui.OboyLazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(list.take(60), key = { key + "_" + it.key }) { e ->
                if (settings.bigCards) {
                    GameCard(e, settings.hideScores, channelsOf(e).size) { onOpen(e) }
                } else {
                    EventCard(e, settings.hideScores) { onOpen(e) }
                }
            }
        }
    }
}

@Composable
private fun RowTitle(title: String, count: Int) {
    Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(8.dp))
        Text(count.toString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

internal fun sideColor(side: Side?, fallback: Color): Color =
    side?.color?.let { Color(it or 0xFF000000L) } ?: fallback

/** Kick-off text for badges: "IN 12 MIN", "TOMORROW 20:00", "SAT 18:30". */
internal fun startBadge(e: SportEvent): String {
    val left = e.startSec - SportsRepository.nowSec()
    if (left in 0..3599) return "IN ${(left / 60).coerceAtLeast(1)} MIN"
    if (left in 3600..6 * 3600) return "IN ${left / 3600} H ${(left % 3600) / 60}"
    val t = Instant.fromEpochSeconds(e.startSec).toLocalDateTime(TimeZone.currentSystemDefault())
    val dayDiff = (t.date.toEpochDays() - SportsRepository.dateOf(0).toEpochDays()).toInt()
    val time = clockText(e.startSec)
    return when (dayDiff) {
        0 -> time
        1 -> "TOMORROW $time"
        -1 -> "YESTERDAY"
        else -> t.dayOfWeek.name.take(3) + " " + time
    }
}

/** Picture for a game: the two teams' colours split across the card, crests and the score or "vs". */
@Composable
internal fun MatchArt(e: SportEvent, hideScores: Boolean, big: Boolean, modifier: Modifier = Modifier) {
    val colours = SportsRepository.settings.collectAsState().value.teamColours
    val left = if (colours == "off") Color(0xFF2B3446) else sideColor(e.home, Color(0xFF2B3446))
    val right = if (colours == "off") Color(0xFF3A2430) else sideColor(e.away, Color(0xFF3A2430))
    val shade = when (colours) { "full" -> 0f; "off" -> 0.22f; else -> 0.38f }
    Box(modifier.clip(RoundedCornerShape(if (big) 18.dp else 12.dp))) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(right)
            val p = Path().apply {
                moveTo(0f, 0f); lineTo(size.width * 0.58f, 0f); lineTo(size.width * 0.42f, size.height); lineTo(0f, size.height); close()
            }
            drawPath(p, left)
            drawRect(Color.Black.copy(alpha = shade))
            drawLine(Color.White.copy(alpha = 0.18f), Offset(size.width * 0.58f, 0f), Offset(size.width * 0.42f, size.height), strokeWidth = 3f)
        }
        val crest = if (big) 74.dp else 44.dp
        if (e.headToHead) {
            Row(Modifier.fillMaxSize().padding(start = if (big) 22.dp else 12.dp, end = if (big) 22.dp else 12.dp, bottom = if (big) 0.dp else 14.dp), verticalAlignment = Alignment.CenterVertically) {
                TeamMark(e.home!!, crest)
                Spacer(Modifier.weight(1f))
                val center = if (e.state != MatchState.PRE && !hideScores && e.home.score != null) "${e.home.score} – ${e.away!!.score ?: "-"}" else "VS"
                Box(
                    Modifier.background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text(center, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = if (big) 26.sp else 15.sp)
                }
                Spacer(Modifier.weight(1f))
                TeamMark(e.away!!, crest)
            }
        } else {
            Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(sportIcon(e.league.sport), null, tint = Color.White, modifier = Modifier.size(crest * 0.6f))
                Text(e.name, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = if (big) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelMedium)
            }
        }
        val badgeLive = e.state == MatchState.LIVE
        Text(
            when (e.state) { MatchState.LIVE -> "● LIVE"; MatchState.PRE -> startBadge(e); MatchState.POST -> e.detail ?: "FINAL" },
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                .background(if (badgeLive) LiveRed else Color.Black.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
private fun TeamMark(side: Side, size: androidx.compose.ui.unit.Dp) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        // The letters stand in while the badge loads, and stay when there is none.
        var shown by remember(side.logo) { mutableStateOf(false) }
        if (side.logo != null) {
            AsyncImage(model = side.logo, contentDescription = side.name, modifier = Modifier.fillMaxSize(), onSuccess = { shown = true })
        }
        if (!shown) {
            Box(Modifier.fillMaxSize().clip(CircleShape).background(Color.White.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                Text((side.abbr ?: side.short).take(3).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun GameCard(e: SportEvent, hideScores: Boolean, channels: Int, onClick: () -> Unit) {
    Column(Modifier.width(190.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).then(tvCardRoom)) {
        MatchArt(e, hideScores, big = false, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        Spacer(Modifier.height(6.dp))
        Text(
            if (e.headToHead) "${e.home!!.short} vs ${e.away!!.short}" else e.name,
            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                e.leagueName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            if (channels > 0) {
                Text(
                    "$channels ch", style = MaterialTheme.typography.labelSmall, color = SportsAccent, fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun ChannelCard(ch: LiveChannel) {
    Column(Modifier.width(150.dp).clip(RoundedCornerShape(12.dp)).clickable { LiveTvPlayback.play(ch) }.then(tvCardRoom)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
            contentAlignment = Alignment.Center,
        ) {
            if (ch.logo != null) {
                AsyncImage(model = ch.logo, contentDescription = ch.name, modifier = Modifier.fillMaxSize().padding(18.dp))
            } else {
                Text(ch.name.take(14), fontWeight = FontWeight.Bold, maxLines = 2)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(ch.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun HeroGame(e: SportEvent, settings: SportsSettings, channels: List<LiveChannel>, onOpen: (SportEvent) -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
    ) {
        MatchArt(e, settings.hideScores, big = true, modifier = Modifier.fillMaxWidth().aspectRatio(2.1f).clickable { onOpen(e) })
        Column(Modifier.padding(14.dp)) {
            Text(
                e.leagueName.uppercase(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                if (e.headToHead) "${e.home!!.name} vs ${e.away!!.name}" else e.name,
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { channels.firstOrNull()?.let { LiveTvPlayback.play(it) } ?: onOpen(e) },
                    colors = ButtonDefaults.buttonColors(containerColor = LiveRed, contentColor = Color.White),
                ) {
                    Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (channels.isEmpty()) "Find channels" else "Watch")
                }
                e.home?.takeIf { e.headToHead }?.let { home ->
                    val following = settings.follows(e.league.id, home.id)
                    OutlinedButton(onClick = {
                        SportsRepository.toggleTeam(TeamInfo(home.id, home.name, home.logo, e.league.id))
                    }) {
                        Icon(if (following) Icons.Default.Star else Icons.Outlined.StarBorder, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (following) "Following" else "Follow ${home.short}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (channels.isNotEmpty()) {
                    FilledTonalIconButton(onClick = { Multiview.add(channels.first()) }) {
                        Icon(Icons.Default.GridView, "Watch in multiview")
                    }
                }
            }
        }
    }
}

/** Keeps a card's text clear of the remote's outline. */
private val tvCardRoom: Modifier get() = if (DeviceMode.usesRemote) Modifier.padding(6.dp) else Modifier
