package tv.oboy.app.features.iptv

import tv.oboy.app.core.tv.tvSkipFocus
import tv.oboy.app.core.tv.DeviceMode
import tv.oboy.app.core.tv.TvFocusKeeper
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.NotificationsActive
import tv.oboy.app.core.ui.controls.FilterChip
import androidx.compose.material3.Icon
import tv.oboy.app.core.ui.controls.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.toLocalDateTime
import tv.oboy.app.core.ui.OboyScreenSurface
import tv.oboy.app.core.ui.PlatformBackHandler

/** The TV guide grid, as in Freboy TV: channels down the side, programmes across a timeline. */
object TvGuide {
    private val _open = MutableStateFlow(false)
    val open = _open.asStateFlow()
    fun show() { _open.value = true }
    fun close() { _open.value = false }
}

private const val SLOT_MIN = 30
private val PxPerMinute = 6.dp
private val ChannelColumn = 150.dp
private val RowHeight = 64.dp

@Composable
fun TvGuideHost() {
    val open by TvGuide.open.collectAsState()
    if (open) TvFocusKeeper(layer = true) { TvGuideScreen(onBack = TvGuide::close) }
}

@Composable
private fun TvGuideScreen(onBack: () -> Unit) {
    PlatformBackHandler(enabled = true) { onBack() }
    val state by LiveTvRepository.state.collectAsState()
    LaunchedEffect(Unit) { LiveTvRepository.refresh() }
    var onlyFavourites by remember { mutableStateOf(state.favourites.isNotEmpty()) }
    var group by remember { mutableStateOf<String?>(null) }
    val channels = remember(state.sources, state.favourites, state.loading, onlyFavourites, group) {
        val all = if (onlyFavourites) LiveTvRepository.channelsFor(state.favourites) else LiveTvRepository.allChannels()
        (if (group != null) all.filter { it.group == group } else all).take(400)
    }
    val groups = remember(state.sources, state.loading) { LiveTvRepository.allChannels().map { it.group }.distinct().take(200) }
    // The grid starts at the last half hour and runs 6 hours.
    val now = LiveGuide.nowSec()
    val startSec = now - now % (SLOT_MIN * 60)
    val endSec = startSec + 6 * 3600
    val hScroll = rememberScrollState()
    OboyScreenSurface {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (DeviceMode.isTv) Spacer(Modifier.width(8.dp)) else IconButton(onClick = onBack, modifier = Modifier.tvSkipFocus()) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                Text("TV guide", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                val status by XmltvGuide.status.collectAsState()
                status?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            tv.oboy.app.core.ui.OboyLazyRow(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(selected = onlyFavourites, onClick = { onlyFavourites = !onlyFavourites }, label = { Text("Favourites") })
                }
                item { FilterChip(selected = group == null, onClick = { group = null }, label = { Text("All groups") }) }
                items(groups.size) { i ->
                    val g = groups[i]
                    FilterChip(selected = group == g, onClick = { group = g }, label = { Text(LiveTvRepository.groupLabel(g), maxLines = 1) })
                }
            }
            // Time ruler.
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Spacer(Modifier.width(ChannelColumn))
                Box(Modifier.horizontalScroll(hScroll)) {
                    Row {
                        var t = startSec
                        while (t < endSec) {
                            Text(
                                clockText(t),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(PxPerMinute * SLOT_MIN).padding(start = 6.dp),
                            )
                            t += SLOT_MIN * 60
                        }
                    }
                }
            }
            if (channels.isEmpty()) {
                Text(
                    if (state.loading) "Loading channels…" else "No channels here.",
                    modifier = Modifier.padding(24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LazyColumn(Modifier.fillMaxSize()) {
                items(channels, key = { it.id }) { ch ->
                    GuideRow(ch, startSec, endSec, now, hScroll)
                }
            }
        }
    }
}

@Composable
private fun GuideRow(ch: LiveChannel, startSec: Long, endSec: Long, now: Long, hScroll: androidx.compose.foundation.ScrollState) {
    val programmes by produceState(emptyList<LiveProgramme>(), ch.id) {
        value = if (LiveGuide.supports(ch)) runCatching { LiveGuide.day(ch) }.getOrDefault(emptyList()) else emptyList()
    }
    val reminders by ProgrammeReminders.list.collectAsState()
    Row(Modifier.fillMaxWidth().height(RowHeight).padding(vertical = 2.dp)) {
        Row(
            Modifier.width(ChannelColumn).fillMaxHeight().clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                .clickable { LiveTvPlayback.play(ch) }.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(ch.name, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.horizontalScroll(hScroll).fillMaxHeight()) {
            Box(Modifier.width(PxPerMinute * ((endSec - startSec) / 60).toInt()).fillMaxHeight()) {
                val visible = programmes.filter { it.endSec > startSec && it.startSec < endSec }
                if (visible.isEmpty()) {
                    Box(
                        Modifier.padding(start = 4.dp).fillMaxSize().clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.04f)),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text("No guide", modifier = Modifier.padding(start = 10.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall)
                    }
                }
                visible.forEach { p ->
                    val from = maxOf(p.startSec, startSec)
                    val to = minOf(p.endSec, endSec)
                    val live = p.isOn(now)
                    val reminded = reminders.any { it.channelKey == ch.key && it.startSec == p.startSec }
                    Box(
                        Modifier
                            .offset(x = PxPerMinute * ((from - startSec) / 60).toInt())
                            .width(PxPerMinute * ((to - from) / 60).toInt().coerceAtLeast(4))
                            .fillMaxHeight()
                            .padding(start = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (live) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.07f))
                            .border(1.dp, if (live) MaterialTheme.colorScheme.primary.copy(alpha = 0.6f) else Color.Transparent, RoundedCornerShape(10.dp))
                            .clickable {
                                if (p.startSec > now) {
                                    val set = ProgrammeReminders.toggle(ch, p)
                                    tv.oboy.app.core.ui.OboyToastController.show(
                                        if (set) "Reminder set: ${p.title} at ${clockText(p.startSec)}" else "Reminder removed", 2500L,
                                    )
                                } else {
                                    LiveTvPlayback.play(ch)
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (reminded) {
                                    Icon(Icons.Filled.NotificationsActive, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text(p.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(
                                "${clockText(p.startSec)} – ${clockText(p.endSec)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
                // The "now" line.
                if (now in startSec until endSec) {
                    Box(
                        Modifier.offset(x = PxPerMinute * ((now - startSec) / 60).toInt()).width(2.dp).fillMaxHeight()
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
        }
    }
}

private fun clockText(epochSec: Long): String {
    val t = kotlin.time.Instant.fromEpochSeconds(epochSec).toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault())
    return "${t.hour.toString().padStart(2, '0')}:${t.minute.toString().padStart(2, '0')}"
}
