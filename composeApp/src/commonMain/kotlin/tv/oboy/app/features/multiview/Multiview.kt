package tv.oboy.app.features.multiview

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.SwapHoriz
import tv.oboy.app.core.tv.TvInitialFocus
import tv.oboy.app.core.tv.TvType
import tv.oboy.app.features.iptv.LiveGuide
import kotlinx.coroutines.delay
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
import androidx.compose.runtime.key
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
import tv.oboy.app.core.ui.controls.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import tv.oboy.app.core.tv.DeviceMode
import tv.oboy.app.core.tv.usesTvInterface
import tv.oboy.app.core.ui.OboyToastController
import tv.oboy.app.features.iptv.LiveChannel
import tv.oboy.app.features.iptv.LiveTvPlayback
import tv.oboy.app.features.iptv.LiveTvRepository
import tv.oboy.app.features.player.AndroidPlaybackEngine
import tv.oboy.app.features.player.PlatformPlayerSurface
import tv.oboy.app.features.player.PlayerEngineController
import tv.oboy.app.features.player.PlayerResizeMode
import tv.oboy.app.features.servers.ServerStorage

/** Multiview: up to four live channels on screen at once, one of them with sound. */
object Multiview {
    const val MAX_TILES = 4
    private val _tiles = MutableStateFlow<List<LiveChannel>>(emptyList())
    val tiles: StateFlow<List<LiveChannel>> = _tiles.asStateFlow()
    private val _open = MutableStateFlow(false)
    val open: StateFlow<Boolean> = _open.asStateFlow()
    private val _audio = MutableStateFlow(0)
    val audio: StateFlow<Int> = _audio.asStateFlow()

    private const val LAYOUT_KEY = "multiview.layout"
    private val _layout = MutableStateFlow<MultiviewLayout?>(null)
    /** The arrangement that was picked; null until then. */
    val layout: StateFlow<MultiviewLayout?> = _layout.asStateFlow()

    fun loadLayout() {
        if (_layout.value == null) _layout.value = MultiviewLayout.entries.firstOrNull { it.name == ServerStorage.read(LAYOUT_KEY) }
    }

    fun setLayout(layout: MultiviewLayout) {
        _layout.value = layout
        ServerStorage.write(LAYOUT_KEY, layout.name)
    }

    /** Opens Multiview, starting from the channel you watched last when it is still empty. */
    fun open() {
        if (_tiles.value.isEmpty()) LiveTvPlayback.current?.let { _tiles.value = listOf(it) }
        _open.value = true
    }

    fun close() { _open.value = false }

    /** Gives the picture at [index] the first, biggest place; the sound stays with the same channel. */
    fun makeFirst(index: Int) {
        val now = _tiles.value
        val moved = now.getOrNull(index) ?: return
        val heard = now.getOrNull(_audio.value)
        _tiles.value = listOf(moved) + now.filterIndexed { i, _ -> i != index }
        _audio.value = _tiles.value.indexOf(heard).coerceAtLeast(0)
    }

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

/** How the pictures are arranged. */
enum class MultiviewLayout(val label: String) {
    BIG_TOP("One big, three below"),
    BIG_LEFT("One big, three beside"),
    GRID("All the same size"),
    ;

    fun next(): MultiviewLayout = entries[(ordinal + 1) % entries.size]
}

/** Where a picture goes, in parts of the screen. */
internal data class TilePlace(val x: Float, val y: Float, val w: Float, val h: Float)

/** The places for [count] pictures. Each keeps the shape of the screen, so nothing is lost to black bars. */
internal fun multiviewPlaces(layout: MultiviewLayout, count: Int): List<TilePlace> = when {
    count <= 1 -> listOf(TilePlace(0f, 0f, 1f, 1f))
    layout == MultiviewLayout.GRID && count == 2 -> listOf(TilePlace(0f, 0.25f, 0.5f, 0.5f), TilePlace(0.5f, 0.25f, 0.5f, 0.5f))
    layout == MultiviewLayout.GRID -> List(count) { TilePlace((it % 2) * 0.5f, (it / 2) * 0.5f, 0.5f, 0.5f) }
    layout == MultiviewLayout.BIG_TOP -> {
        val below = count - 1
        listOf(TilePlace(1 / 6f, 0f, 2 / 3f, 2 / 3f)) + List(below) { TilePlace((3 - below) / 6f + it / 3f, 2 / 3f, 1 / 3f, 1 / 3f) }
    }
    else -> {
        val beside = count - 1
        listOf(TilePlace(0f, 0.125f, 0.75f, 0.75f)) + List(beside) { TilePlace(0.75f, 0.125f + (3 - beside) * 0.125f + it * 0.25f, 0.25f, 0.25f) }
    }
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
        if (usesTvInterface()) TvType { MultiviewScreen() } else MultiviewScreen()
    }
}

@Composable
private fun MultiviewScreen() {
    val tiles by Multiview.tiles.collectAsState()
    val audio by Multiview.audio.collectAsState()
    var picking by remember { mutableStateOf<Int?>(null) }
    var menuFor by remember { mutableStateOf<Int?>(null) }
    val slots = if (tiles.size < Multiview.MAX_TILES) tiles.size + 1 else tiles.size
    remember { Multiview.loadLayout() }
    val picked by Multiview.layout.collectAsState()
    val layout = picked ?: if (usesTvInterface()) MultiviewLayout.BIG_TOP else MultiviewLayout.GRID
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { Multiview.close() }) { Icon(Icons.Default.Close, "Close multiview", tint = Color.White) }
                Text("Multiview", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text(
                    if (DeviceMode.usesRemote) "OK: hear it, again for options · Hold OK: full screen" else "Tap a picture to hear it, tap again for options",
                    color = Color.White.copy(alpha = 0.6f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    modifier = Modifier.padding(end = 4.dp),
                )
                IconButton(onClick = {
                    Multiview.setLayout(layout.next())
                    OboyToastController.show(layout.next().label)
                }) { Icon(Icons.Default.Dashboard, "Other layout, now: ${layout.label}", tint = Color.White) }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(4.dp)) {
                val places = multiviewPlaces(layout, slots)
                fun Modifier.at(p: TilePlace) = offset(maxWidth * p.x, maxHeight * p.y).size(maxWidth * p.w, maxHeight * p.h).padding(2.dp)
                tiles.forEachIndexed { index, channel ->
                    // Keyed by channel, so a picture that moves or changes size plays on.
                    key(channel.id) {
                        Box(Modifier.at(places[index])) {
                            MultiviewTile(
                                channel = channel,
                                number = index + 1,
                                withSound = index == audio,
                                onClick = { if (index == audio) menuFor = index else Multiview.setAudio(index) },
                                onLongClick = { Multiview.close(); LiveTvPlayback.play(channel) },
                            )
                        }
                    }
                }
                if (tiles.size < slots) Box(Modifier.at(places[tiles.size])) { AddTile { picking = tiles.size } }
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
                        TvInitialFocus {
                            MenuRow(Icons.Default.Fullscreen, "Watch full screen") {
                                menuFor = null
                                Multiview.close()
                                LiveTvPlayback.play(ch)
                            }
                        }
                        if (index > 0 && layout != MultiviewLayout.GRID) MenuRow(Icons.Default.Dashboard, "Make this the big picture") {
                            menuFor = null
                            Multiview.makeFirst(index)
                        }
                        MenuRow(Icons.Default.SwapHoriz, "Change channel") { menuFor = null; picking = index }
                        MenuRow(Icons.Default.Close, "Remove") { menuFor = null; Multiview.remove(index) }
                    }
                },
                // With a remote Back closes it, and the highlight starts on the first choice instead.
                confirmButton = { if (!DeviceMode.usesRemote) TextButton(onClick = { menuFor = null }) { Text("Close") } },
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MultiviewTile(channel: LiveChannel, number: Int, withSound: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    // The same channel from other places: the next one is tried when one doesn't play.
    val copies = remember(channel.id) { listOf(channel) + channel.alternatives }
    var copy by remember(channel.id) { mutableStateOf(0) }
    val resolved by produceState<Result<Pair<String, Map<String, String>>>?>(null, channel.id, copy) {
        value = null
        value = runCatching { LiveTvRepository.resolve(copies[copy]) }
    }
    var controller by remember(channel.id, copy) { mutableStateOf<PlayerEngineController?>(null) }
    LaunchedEffect(controller, withSound) { controller?.setMuted(!withSound) }
    val programme by produceState<String?>(null, channel.id) {
        if (!LiveGuide.supports(channel)) return@produceState
        while (true) {
            val now = runCatching { LiveGuide.nowNext(channel).firstOrNull() }.getOrNull()?.takeIf { it.startSec <= LiveGuide.nowSec() }
            value = now?.title
            delay(60_000)
        }
    }
    var loading by remember(channel.id, copy) { mutableStateOf(true) }
    var error by remember(channel.id, copy) { mutableStateOf<String?>(null) }
    LaunchedEffect(error) { if (error != null && copy < copies.lastIndex) copy++ }
    Box(
        Modifier.fillMaxSize()
            .background(Color.Black, RoundedCornerShape(8.dp))
            .border(if (withSound) 2.dp else 1.dp, if (withSound) Color.White.copy(alpha = if (DeviceMode.usesRemote) 0.5f else 1f) else Color.White.copy(alpha = 0.15f), RoundedCornerShape(8.dp)),
    ) {
        when (val r = resolved) {
            null -> Unit
            else -> r.onSuccess { (url, headers) ->
                key(copy) {
                    PlatformPlayerSurface(
                        sourceUrl = url,
                        sourceHeaders = headers,
                        streamType = "live",
                        modifier = Modifier.fillMaxSize().padding(2.dp),
                        playWhenReady = true,
                        resizeMode = PlayerResizeMode.Fit,
                        // Several pictures at once: the light engine handles that best on phones and TVs.
                        playbackEngine = AndroidPlaybackEngine.ExoPlayer,
                        onControllerReady = { c -> controller = c; c.setMuted(!withSound) },
                        onSnapshot = { s -> loading = s.isLoading },
                        onError = { e -> error = e },
                    )
                }
            }.onFailure { error = it.message ?: "Couldn't open this channel." }
        }
        // Clicks land on this layer so the video surface underneath never takes them.
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).combinedClickable(onLongClick = onLongClick, onClick = onClick))
        if ((resolved == null || loading) && error == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center).size(32.dp), color = Color.White)
        }
        error?.let {
            Text(it, color = Color.White, style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.Center).padding(12.dp))
        }
        Row(
            Modifier.align(Alignment.TopStart).padding(start = 6.dp, top = 6.dp, bottom = 6.dp, end = if (withSound) 88.dp else 6.dp)
                .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("P$number", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(7.dp))
            Text(channel.name, color = Color.White, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            programme?.let {
                Spacer(Modifier.width(7.dp))
                Text(it, color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (withSound) Row(
            Modifier.align(Alignment.TopEnd).padding(6.dp).background(Color.White, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Filled.VolumeUp, null, tint = Color.Black, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
            Text("SOUND", color = Color.Black, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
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
