package tv.oboy.app.features.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.datetime.toLocalDateTime
import tv.oboy.app.core.ui.oboy
import tv.oboy.app.features.iptv.LiveChannel
import tv.oboy.app.features.iptv.LiveGuide
import tv.oboy.app.features.iptv.LiveProgramme
import tv.oboy.app.features.iptv.LiveTvPlayback
import tv.oboy.app.features.iptv.LiveTvRepository

/** Your favourite channels, or the first ones without any, from every playlist or from [connectionId]. */
@Composable
internal fun rememberLiveNowChannels(connectionId: String? = null): List<LiveChannel> {
    val state by LiveTvRepository.state.collectAsState()
    LaunchedEffect(Unit) { LiveTvRepository.refresh() }
    return remember(state.favourites, state.sources, state.loading, connectionId) {
        val mine = { list: List<LiveChannel> ->
            if (connectionId == null) list else list.filter { it.connectionId == connectionId }
        }
        mine(LiveTvRepository.channelsFor(state.favourites)).ifEmpty { mine(LiveTvRepository.allChannels()).take(20) }.take(30)
    }
}

/** Freboy TV layout: "Live now" with your favourite channels (or the first ones) and a clock. */
@Composable
internal fun FreboyLiveNow(modifier: Modifier = Modifier, connectionId: String? = null) {
    val channels = rememberLiveNowChannels(connectionId)
    Column(modifier.fillMaxWidth().padding(top = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Live now",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.oboy.colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            FreboyClock()
        }
        if (channels.isEmpty()) {
            Text(
                "Add a playlist in Live TV to see your channels here.",
                color = MaterialTheme.oboy.colors.textSecondary,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
            )
            return@Column
        }
        Spacer(Modifier.height(10.dp))
        tv.oboy.app.core.ui.OboyLazyRow(
            contentPadding = PaddingValues(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(channels, key = { it.connectionId + "/" + it.id }) { channel -> LiveNowCard(channel) }
        }
    }
}

@Composable
private fun FreboyClock() {
    var text by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        while (true) {
            val t = kotlin.time.Clock.System.now().toLocalDateTime(kotlinx.datetime.TimeZone.currentSystemDefault())
            text = "${t.hour.toString().padStart(2, '0')}:${t.minute.toString().padStart(2, '0')}"
            delay(10_000)
        }
    }
    Text(text, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.oboy.colors.textPrimary)
}

@Composable
private fun LiveNowCard(channel: LiveChannel) {
    val tokens = MaterialTheme.oboy
    val now by produceState<LiveProgramme?>(null, channel.id) {
        value = if (LiveGuide.supports(channel)) LiveGuide.nowNext(channel).firstOrNull() else null
    }
    Column(
        Modifier
            .width(224.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(tokens.colors.surface)
            .clickable { LiveTvPlayback.play(channel) }
            .padding(14.dp),
    ) {
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(8.dp)).background(tokens.colors.accent.copy(alpha = 0.35f)),
            contentAlignment = Alignment.Center,
        ) {
            if (!channel.logo.isNullOrBlank()) {
                AsyncImage(model = channel.logo, contentDescription = null, modifier = Modifier.size(38.dp))
            } else {
                Text(
                    channel.name.filter { it.isLetterOrDigit() }.take(2).uppercase(),
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(channel.name, fontWeight = FontWeight.Bold, color = tokens.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            now?.title ?: channel.group,
            color = tokens.colors.textSecondary,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
        val p = now
        if (p != null && p.endSec > p.startSec) {
            val progress = ((LiveGuide.nowSec() - p.startSec).toFloat() / (p.endSec - p.startSec)).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(3.dp),
                color = tokens.colors.accent,
                trackColor = Color.White.copy(alpha = 0.15f),
                drawStopIndicator = {},
            )
        } else {
            Spacer(Modifier.height(3.dp))
        }
    }
}

/** Freboy TV's Home header: the app badge and name, with sports and search buttons. */
@Composable
internal fun FreboyHomeHeader(modifier: Modifier = Modifier, onSearchClick: (() -> Unit)? = null) {
    val tokens = MaterialTheme.oboy
    Row(
        modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(tokens.colors.accent),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "O",
                fontWeight = FontWeight.Black,
                color = if (tokens.colors.accent.luminance() > 0.5f) Color.Black else Color.White,
            )
        }
        Spacer(Modifier.width(10.dp))
        HomeFilterPicker()
        Spacer(Modifier.weight(1f))
        if (onSearchClick != null) {
            HomeSearchButton(onSearchClick, floating = false)
            Spacer(Modifier.width(8.dp))
        }
        Box(
            Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color.White.copy(alpha = 0.08f))
                .clickable { tv.oboy.app.features.sports.SportsOverlay.open() },
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.material3.Icon(
                androidx.compose.material.icons.Icons.Filled.EmojiEvents,
                contentDescription = "Sports",
                tint = tokens.colors.textPrimary,
            )
        }
    }
}
