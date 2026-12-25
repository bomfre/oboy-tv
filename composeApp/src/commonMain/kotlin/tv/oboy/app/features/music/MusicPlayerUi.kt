package tv.oboy.app.features.music

import tv.oboy.app.core.tv.TvFocusKeeper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import tv.oboy.app.core.ui.controls.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import tv.oboy.app.core.ui.controls.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import tv.oboy.app.core.ui.controls.OutlinedButton
import tv.oboy.app.core.ui.controls.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import tv.oboy.app.core.ui.Menu
import tv.oboy.app.core.ui.MenuItem
import tv.oboy.app.core.ui.PlatformBackHandler
import tv.oboy.app.core.ui.oboy

internal val MusicMiniPlayerHeight = 64.dp

/** The small bar above the tabs while there is music. */
@Composable
internal fun MusicMiniPlayer(modifier: Modifier = Modifier) {
    val state by MusicPlayer.state.collectAsState()
    val track = state.track ?: return
    val tokens = MaterialTheme.oboy
    Column(
        modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 12.dp).height(MusicMiniPlayerHeight - 6.dp)
            .clip(RoundedCornerShape(18.dp)).background(tokens.colors.surfacePopover).clickable(onClick = MusicUi::openPlayer),
    ) {
        Row(
            Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MusicArtwork(track.artwork, 42.dp)
            Column(Modifier.weight(1f)) {
                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = tokens.colors.textPrimary)
                Text(
                    state.error ?: track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                    color = if (state.error != null) tokens.colors.danger else tokens.colors.textMuted,
                )
            }
            PlayPauseButton(state, 40.dp)
            IconButton(onClick = MusicPlayer::next, enabled = state.hasNext, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.SkipNext, "Next song") }
            IconButton(onClick = MusicPlayer::close, modifier = Modifier.size(36.dp)) { Icon(Icons.Rounded.Close, "Stop the music") }
        }
        LinearProgressIndicator(
            progress = { fraction(state) }, modifier = Modifier.fillMaxWidth().height(2.dp),
            color = tokens.colors.accent, trackColor = tokens.colors.borderSubtle, drawStopIndicator = {},
        )
    }
}

private fun fraction(state: MusicPlayerState): Float =
    if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f

@Composable
private fun PlayPauseButton(state: MusicPlayerState, size: Dp, filled: Boolean = false, modifier: Modifier = Modifier) {
    val tokens = MaterialTheme.oboy
    Box(
        modifier.size(size).clip(CircleShape)
            .background(if (filled) tokens.colors.accent else Color.Transparent)
            .clickable(onClick = MusicPlayer::toggle),
        contentAlignment = Alignment.Center,
    ) {
        val tint = if (filled) tokens.colors.onAccent else tokens.colors.textPrimary
        if (state.loading) {
            CircularProgressIndicator(Modifier.size(size * 0.5f), color = tint, strokeWidth = 2.dp)
        } else {
            Icon(
                if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (state.playing) "Pause" else "Play",
                tint = tint, modifier = Modifier.size(size * 0.6f),
            )
        }
    }
}

/** The full player, over every page. */
@Composable
internal fun MusicPlayerHost() {
    val open by MusicUi.playerOpen.collectAsState()
    val state by MusicPlayer.state.collectAsState()
    AnimatedVisibility(
        visible = open && state.track != null,
        enter = slideInVertically { it }, exit = slideOutVertically { it },
    ) {
        PlatformBackHandler(enabled = true, onBack = MusicUi::closePlayer)
        val playButton = remember { FocusRequester() }
        TvFocusKeeper(layer = true, first = playButton) { MusicPlayerScreen(state, playButton) }
    }
}

@Composable
private fun MusicPlayerScreen(state: MusicPlayerState, playButton: FocusRequester) {
    val track = state.track ?: return
    val tokens = MaterialTheme.oboy
    var panel by remember { mutableStateOf(if (MusicUi.lyricsShown) MusicPanel.LYRICS else MusicPanel.COVER) }
    fun show(wanted: MusicPanel) {
        panel = if (panel == wanted) MusicPanel.COVER else wanted
        MusicUi.lyricsShown = panel == MusicPanel.LYRICS
    }
    var showMenu by remember { mutableStateOf(false) }
    Box(
        // The empty pointer input keeps taps from the page behind. Consuming them here instead would cancel
        // a tap on one of the buttons below whenever the finger moves a little.
        Modifier.fillMaxSize().background(tokens.colors.background.copy(alpha = 1f)).pointerInput(Unit) {}
            .background(Brush.verticalGradient(listOf(tokens.colors.accent.copy(alpha = 0.28f), tokens.colors.background.copy(alpha = 0f)))),
    ) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 20.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = MusicUi::closePlayer) { Icon(Icons.Rounded.KeyboardArrowDown, "Close player", Modifier.size(32.dp)) }
                Text(
                    sourceText(state), Modifier.weight(1f), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelMedium, color = tokens.colors.textMuted,
                )
                IconButton(onClick = { showMenu = true }) { Icon(Icons.Rounded.MoreVert, "More") }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                if (maxWidth > maxHeight) {
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(40.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                            MusicPanelContent(panel, state, track, Modifier.padding(vertical = 24.dp).aspectRatio(1f)) { show(MusicPanel.LYRICS) }
                        }
                        Box(Modifier.weight(1f)) { MusicControls(state, track, panel, playButton, ::show) }
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                            MusicPanelContent(panel, state, track, Modifier.fillMaxWidth().widthIn(max = 480.dp).aspectRatio(1f)) { show(MusicPanel.LYRICS) }
                        }
                        MusicControls(state, track, panel, playButton, ::show)
                    }
                }
            }
        }
    }
    if (showMenu) MusicTrackSheet(track, onDismiss = { showMenu = false })
}

/** What the large part of the player shows. */
private enum class MusicPanel { COVER, LYRICS, QUEUE }

/** [onLyrics] switches between the cover and the lyrics. */
@Composable
private fun MusicPanelContent(panel: MusicPanel, state: MusicPlayerState, track: MusicTrack, cover: Modifier, onLyrics: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    when (panel) {
        MusicPanel.COVER -> MusicArtwork(track.artwork, null, cover.clip(shape).clickable(onClickLabel = "Show the lyrics", onClick = onLyrics), shape)
        MusicPanel.LYRICS -> MusicLyricsPanel(state, track, onCover = onLyrics)
        MusicPanel.QUEUE -> MusicQueue(state)
    }
}

private fun sourceText(state: MusicPlayerState): String {
    val stream = state.stream ?: return if (state.loading) "Looking for this song" else ""
    return listOf(stream.sourceName, stream.quality).filter { it.isNotBlank() }.joinToString(" · ")
}

@Composable
private fun MusicControls(state: MusicPlayerState, track: MusicTrack, panel: MusicPanel, playButton: FocusRequester, onPanel: (MusicPanel) -> Unit) {
    val tokens = MaterialTheme.oboy
    val library by MusicLibrary.state.collectAsState()
    var dragging by remember(track.key) { mutableStateOf<Float?>(null) }
    var sleepMenu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(track.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = tokens.colors.textPrimary)
                Text(track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium, color = tokens.colors.textMuted)
            }
            val liked = library.isLiked(track)
            IconButton(onClick = { MusicLibrary.toggleLike(track) }) {
                Icon(
                    if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, if (liked) "Remove from Library" else "Add to Library",
                    tint = if (liked) tokens.colors.accent else tokens.colors.textPrimary,
                )
            }
        }
        if (state.error != null) {
            Text(state.error, color = tokens.colors.danger, style = MaterialTheme.typography.bodyMedium)
            if (state.needsAddon) Button(onClick = MusicUi::openAddons) { Text("Open Addons") }
            else OutlinedButton(onClick = MusicPlayer::resume) { Text("Try again") }
        }
        Slider(
            value = dragging ?: fraction(state),
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { MusicPlayer.seekTo((it * state.durationMs).toLong()) }
                dragging = null
            },
            enabled = state.stream != null && state.durationMs > 0,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val shown = dragging?.let { (it * state.durationMs).toLong() } ?: state.positionMs
            Text(musicTime(shown), style = MaterialTheme.typography.labelMedium, color = tokens.colors.textMuted)
            Text(musicTime(state.durationMs), style = MaterialTheme.typography.labelMedium, color = tokens.colors.textMuted)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            ToggleIcon(Icons.Rounded.Shuffle, "Shuffle", state.shuffle, MusicPlayer::toggleShuffle)
            IconButton(onClick = MusicPlayer::previous, modifier = Modifier.size(56.dp)) { Icon(Icons.Rounded.SkipPrevious, "Previous song", Modifier.size(40.dp)) }
            PlayPauseButton(state, 72.dp, filled = true, modifier = Modifier.focusRequester(playButton))
            IconButton(onClick = MusicPlayer::next, modifier = Modifier.size(56.dp)) { Icon(Icons.Rounded.SkipNext, "Next song", Modifier.size(40.dp)) }
            ToggleIcon(
                if (state.repeat == MusicRepeat.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                when (state.repeat) { MusicRepeat.OFF -> "Repeat is off"; MusicRepeat.ALL -> "Repeating the queue"; MusicRepeat.ONE -> "Repeating this song" },
                state.repeat != MusicRepeat.OFF, MusicPlayer::cycleRepeat,
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Box {
                ToggleIcon(Icons.Rounded.Bedtime, "Sleep timer", state.sleepAtMs != null || state.sleepAfterTrack) { sleepMenu = true }
                Menu(expanded = sleepMenu, onDismissRequest = { sleepMenu = false }) {
                    fun pick(minutes: Int?) { MusicPlayer.setSleepTimer(minutes); sleepMenu = false }
                    if (state.sleepAtMs != null || state.sleepAfterTrack) MenuItem("Turn off sleep timer", onClick = { pick(null) })
                    MenuItem("End of this song", onClick = { pick(0) })
                    listOf(15, 30, 45, 60).forEach { m -> MenuItem("$m minutes", onClick = { pick(m) }) }
                }
            }
            ToggleIcon(Icons.Rounded.Lyrics, "Lyrics", panel == MusicPanel.LYRICS) { onPanel(MusicPanel.LYRICS) }
            ToggleIcon(Icons.AutoMirrored.Rounded.QueueMusic, "Queue", panel == MusicPanel.QUEUE) { onPanel(MusicPanel.QUEUE) }
        }
    }
}

@Composable
private fun ToggleIcon(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(icon, label, tint = if (on) MaterialTheme.oboy.colors.accent else MaterialTheme.oboy.colors.textMuted)
    }
}

@Composable
private fun MusicQueue(state: MusicPlayerState) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = state.index.coerceAtLeast(0))
    LazyColumn(Modifier.fillMaxSize(), state = listState) {
        itemsIndexed(state.queue) { index, track ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(if (index == state.index) MaterialTheme.oboy.colors.accent.copy(alpha = 0.12f) else Color.Transparent)
                    .clickable { MusicPlayer.jumpTo(index) }.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                MusicArtwork(track.artwork, 44.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        track.title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (index == state.index) MaterialTheme.oboy.colors.accent else MaterialTheme.oboy.colors.textPrimary,
                    )
                    Text(track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.oboy.colors.textMuted)
                }
                if (index != state.index) {
                    IconButton(onClick = { MusicPlayer.removeAt(index) }) { Icon(Icons.Rounded.Close, "Remove ${track.title} from the queue") }
                }
            }
        }
    }
}
