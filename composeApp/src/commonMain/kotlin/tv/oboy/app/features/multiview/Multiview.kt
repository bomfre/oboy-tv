package tv.oboy.app.features.multiview

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.SwapHoriz
import tv.oboy.app.core.ui.controls.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import tv.oboy.app.core.ui.controls.IconButton
import androidx.compose.material3.MaterialTheme
import tv.oboy.app.core.ui.controls.OutlinedTextField
import androidx.compose.material3.Text
import tv.oboy.app.core.ui.controls.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import tv.oboy.app.core.ui.controls.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import tv.oboy.app.features.iptv.LiveChannel
import tv.oboy.app.features.iptv.LiveTvPlayback
import tv.oboy.app.features.iptv.LiveTvRepository
import tv.oboy.app.features.player.AndroidPlaybackEngine
import tv.oboy.app.features.player.PlatformPlayerSurface
import tv.oboy.app.features.player.PlayerEngineController
import tv.oboy.app.features.player.PlayerResizeMode

/** Multiview: up to four live channels on screen at once, one of them with sound. */
object Multiview {
    const val MAX_TILES = 4
    private val _tiles = MutableStateFlow<List<LiveChannel>>(emptyList())
    val tiles: StateFlow<List<LiveChannel>> = _tiles.asStateFlow()
    private val _open = MutableStateFlow(false)
    val open: StateFlow<Boolean> = _open.asStateFlow()
    private val _audio = MutableStateFlow(0)
    val audio: StateFlow<Int> = _audio.asStateFlow()

    fun open() { _open.value = true }
    fun close() { _open.value = false }

    /** Adds [channel] (replacing the last one when all four places are full) and opens Multiview. */
    fun add(channel: LiveChannel) {
        val now = _tiles.value.filterNot { it.id == channel.id }
        _tiles.value = if (now.size >= MAX_TILES) now.dropLast(1) + channel else now + channel
        _open.value = true
    }

    fun replace(index: Int, channel: LiveChannel) {
        _tiles.value = _tiles.value.toMutableList().also { if (index in it.indices) it[index] = channel else it.add(channel) }
    }

    fun remove(index: Int) {
        _tiles.value = _tiles.value.filterIndexed { i, _ -> i != index }
        if (_audio.value >= _tiles.value.size) _audio.value = 0
    }

    fun setAudio(index: Int) { _audio.value = index }
}

@Composable
fun MultiviewHost() {
    val open by Multiview.open.collectAsState()
    if (!open) return
    LaunchedEffect(Unit) { tv.oboy.app.features.music.MusicPlayer.yieldToVideo() }
    Dialog(
        onDismissRequest = { Multiview.close() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        MultiviewScreen()
    }
}

@Composable
private fun MultiviewScreen() {
    val tiles by Multiview.tiles.collectAsState()
    val audio by Multiview.audio.collectAsState()
    var picking by remember { mutableStateOf<Int?>(null) }
    var menuFor by remember { mutableStateOf<Int?>(null) }
    val slots = if (tiles.size < Multiview.MAX_TILES) tiles.size + 1 else tiles.size
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { Multiview.close() }) { Icon(Icons.Default.Close, "Close multiview", tint = Color.White) }
                Text("Multiview", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text(
                    "Tap a picture to hear it, tap again for options",
                    color = Color.White.copy(alpha = 0.6f),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(end = 12.dp),
                )
            }
            val rows: List<List<Int>> = when (slots) {
                1 -> listOf(listOf(0))
                2 -> listOf(listOf(0, 1))
                else -> listOf(listOf(0, 1), listOf(2, 3))
            }
            Column(Modifier.weight(1f).fillMaxWidth().padding(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                rows.forEach { row ->
                    Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEach { index ->
                            Box(Modifier.weight(1f).fillMaxSize()) {
                                when {
                                    index < tiles.size -> MultiviewTile(
                                        channel = tiles[index],
                                        withSound = index == audio,
                                        onClick = { if (index == audio) menuFor = index else Multiview.setAudio(index) },
                                    )
                                    index < slots -> AddTile { picking = tiles.size }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    menuFor?.let { index ->
        val ch = tiles.getOrNull(index)
        if (ch == null) { menuFor = null } else {
            AlertDialog(
                onDismissRequest = { menuFor = null },
                title = { Text(ch.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                text = {
                    Column {
                        MenuRow(Icons.Default.Fullscreen, "Watch full screen") {
                            menuFor = null
                            Multiview.close()
                            LiveTvPlayback.play(ch)
                        }
                        MenuRow(Icons.Default.SwapHoriz, "Change channel") { menuFor = null; picking = index }
                        MenuRow(Icons.Default.Close, "Remove") { menuFor = null; Multiview.remove(index) }
                    }
                },
                confirmButton = { TextButton(onClick = { menuFor = null }) { Text("Close") } },
            )
        }
    }
    picking?.let { index ->
        ChannelPicker(
            onPick = { ch -> picking = null; if (index < tiles.size) Multiview.replace(index, ch) else Multiview.add(ch) },
            onDismiss = { picking = null },
        )
    }
}

@Composable
private fun MenuRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip12().clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null)
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

private fun Modifier.clip12(): Modifier = this.then(Modifier.background(Color.Transparent, RoundedCornerShape(12.dp)))

@Composable
private fun AddTile(onClick: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(Color(0xFF111318), RoundedCornerShape(8.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(36.dp))
            Text("Add channel", color = Color.White.copy(alpha = 0.8f))
            Text("Up to ${Multiview.MAX_TILES}", color = Color.White.copy(alpha = 0.5f), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun MultiviewTile(channel: LiveChannel, withSound: Boolean, onClick: () -> Unit) {
    val resolved by produceState<Result<Pair<String, Map<String, String>>>?>(null, channel.id) {
        value = runCatching { LiveTvRepository.resolve(channel) }
    }
    var controller by remember(channel.id) { mutableStateOf<PlayerEngineController?>(null) }
    LaunchedEffect(controller, withSound) { controller?.setMuted(!withSound) }
    var loading by remember(channel.id) { mutableStateOf(true) }
    var error by remember(channel.id) { mutableStateOf<String?>(null) }
    Box(
        Modifier.fillMaxSize()
            .background(Color.Black)
            .border(if (withSound) 2.dp else 1.dp, if (withSound) Color.White else Color.White.copy(alpha = 0.15f)),
    ) {
        when (val r = resolved) {
            null -> Unit
            else -> r.onSuccess { (url, headers) ->
                PlatformPlayerSurface(
                    sourceUrl = url,
                    sourceHeaders = headers,
                    streamType = "live",
                    modifier = Modifier.fillMaxSize(),
                    playWhenReady = true,
                    resizeMode = PlayerResizeMode.Fit,
                    // Several pictures at once: the light engine handles that best on phones and TVs.
                    playbackEngine = AndroidPlaybackEngine.ExoPlayer,
                    onControllerReady = { c -> controller = c; c.setMuted(!withSound) },
                    onSnapshot = { s -> loading = s.isLoading },
                    onError = { e -> error = e },
                )
            }.onFailure { error = it.message ?: "Couldn't open this channel." }
        }
        // Clicks land on this layer so the video surface underneath never takes them.
        Box(Modifier.fillMaxSize().clickable(onClick = onClick))
        if ((resolved == null || loading) && error == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(32.dp), color = Color.White)
        }
        error?.let {
            Text(it, color = Color.White, style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.Center).padding(12.dp))
        }
        Row(
            Modifier.align(Alignment.TopStart).padding(6.dp)
                .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (withSound) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                null, tint = Color.White, modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(channel.name, color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ChannelPicker(onPick: (LiveChannel) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val all = remember { LiveTvRepository.allChannels() }
    val shown = remember(query, all) {
        val q = query.trim().lowercase()
        (if (q.isEmpty()) all else all.filter { it.name.lowercase().contains(q) || it.group.lowercase().contains(q) }).take(300)
    }
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().height(520.dp)
                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(20.dp))
                .padding(16.dp),
        ) {
            Text("Add a channel", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(query, { query = it }, placeholder = { Text("Search channels") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            if (all.isEmpty()) {
                Text("No live channels yet. Add an IPTV source first.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LazyColumn(Modifier.weight(1f)) {
                itemsIndexed(shown, key = { i, c -> "$i|${c.id}" }) { _, ch ->
                    Column(Modifier.fillMaxWidth().clickable { onPick(ch) }.padding(vertical = 10.dp, horizontal = 4.dp)) {
                        Text(ch.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            tv.oboy.app.features.iptv.IptvNames.cleanCategory(ch.group),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("Cancel") }
        }
    }
}
