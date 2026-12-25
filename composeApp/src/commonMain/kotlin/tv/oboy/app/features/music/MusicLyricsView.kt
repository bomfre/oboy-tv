package tv.oboy.app.features.music

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.time.TimeSource
import tv.oboy.app.core.tv.DeviceMode
import tv.oboy.app.core.tv.tvScrollKeys
import tv.oboy.app.core.ui.controls.FilterChip
import tv.oboy.app.core.ui.controls.OutlinedButton
import tv.oboy.app.core.ui.oboy

/** How long the lyrics stay where the person scrolled to before they follow the song again. */
private const val BROWSE_MS = 4_000L
/** The highlight arrives a moment early, so that a line can be read before it is sung. */
private const val LEAD_MS = 150L

/** The lyrics of the song that is playing, in the place of its picture. [onCover] brings the picture back. */
@Composable
internal fun MusicLyricsPanel(state: MusicPlayerState, track: MusicTrack, onCover: () -> Unit) {
    val tokens = MaterialTheme.oboy
    val settings by MusicPreferences.settings.collectAsState()
    var attempt by remember(track.key) { mutableIntStateOf(0) }
    // Some addons don't say how long a song is. Its length tells recordings apart, so wait until it is known.
    val lengthKnown = track.durationSec > 0 || state.durationMs > 0 || state.playing || state.error != null
    val wanted by rememberUpdatedState(if (track.durationSec > 0) track else track.copy(durationSec = (state.durationMs / 1000).toInt()))
    val found by produceState<LyricsState>(LyricsState.Loading, track.key, lengthKnown, attempt) {
        value = LyricsState.Loading
        if (lengthKnown) MusicLyrics.lyrics(wanted).collect { value = it }
    }
    val lyrics = (found as? LyricsState.Found)?.lyrics
    // A sample starts somewhere in the middle of the song, so the times of the lines mean nothing for it.
    val follows = lyrics != null && lyrics.lines.isNotEmpty() && state.stream?.isPreview != true
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MusicArtwork(track.artwork, 40.dp, Modifier.clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = "Show the cover", onClick = onCover))
            Text(
                lyrics?.source?.takeIf { it.isNotEmpty() }?.let { "Lyrics from $it" }.orEmpty(), Modifier.weight(1f),
                maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium, color = tokens.colors.textMuted,
            )
            if (follows && lyrics.hasWords) {
                FilterChip(
                    settings.lyricsWordByWord, { MusicPreferences.update { it.copy(lyricsWordByWord = !it.lyricsWordByWord) } },
                    label = { Text("Word by word") },
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when {
                found is LyricsState.Loading -> CircularProgressIndicator(color = tokens.colors.accent)
                found is LyricsState.Failed -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LyricsNote("The lyrics couldn't be loaded. Check your connection.")
                    OutlinedButton(onClick = { attempt++ }) { Text("Try again") }
                }
                lyrics == null -> LyricsNote("Nobody has added lyrics for this song yet.")
                follows -> TimedLyrics(state, lyrics, settings.lyricsWordByWord)
                lyrics.instrumental -> LyricsNote("This song has no words.")
                else -> PlainLyrics(lyrics.text, track.key)
            }
        }
    }
}

@Composable
private fun LyricsNote(text: String) {
    Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.oboy.colors.textMuted)
}

@Composable
private fun PlainLyrics(text: String, key: String) {
    val scroll = remember(key) { ScrollState(0) }
    Text(
        text, Modifier.fillMaxSize().tvScrollKeys(scroll, alone = scroll.maxValue > 0).verticalScroll(scroll).padding(vertical = 12.dp),
        style = MaterialTheme.typography.titleMedium.copy(lineHeight = MaterialTheme.typography.titleMedium.lineHeight * 1.3f),
        color = MaterialTheme.oboy.colors.textPrimary,
    )
}

/** Where the song is, smooth enough to move the highlight through a word. Frames are only used for [words]. */
@Composable
private fun rememberSongPosition(state: MusicPlayerState, words: Boolean): State<Long> {
    val position = remember(state.track?.key) { mutableLongStateOf(MusicPlayer.livePositionMs) }
    val running = state.playing && !state.loading
    LaunchedEffect(state.track?.key, running, words) {
        val started = TimeSource.Monotonic.markNow()
        val clock = LyricsClock()
        while (true) {
            val now = started.elapsedNow().inWholeMilliseconds
            position.longValue = clock.at(now, running) { MusicPlayer.livePositionMs }
            if (running && words) withFrameMillis { } else delay(if (running) 60 else 200)
        }
    }
    return position
}

/**
 * Fills in the time between what the audio player tells. Players round their position or only change it a
 * few times a second, which would make the highlight stutter.
 */
internal class LyricsClock {
    private var askedAt = Long.MIN_VALUE
    private var told = Long.MIN_VALUE
    private var toldAt = 0L
    private var base = 0L
    private var baseAt = 0L

    fun at(nowMs: Long, running: Boolean, ask: () -> Long): Long {
        if (askedAt == Long.MIN_VALUE || !running || nowMs - askedAt >= ASK_MS) {
            askedAt = nowMs
            val position = ask()
            val expected = base + nowMs - baseAt
            val moved = position != told
            when {
                told == Long.MIN_VALUE || !running || abs(position - expected) > JUMP_MS && moved -> { base = position; baseAt = nowMs }
                // Drift is taken away little by little, so nobody sees it.
                moved -> { base = expected + (position - expected) / 4; baseAt = nowMs }
                // The song itself has stopped, for example to load more.
                nowMs - toldAt > STALL_MS -> { base = position; baseAt = nowMs }
            }
            if (moved) { told = position; toldAt = nowMs }
        }
        return if (running) base + nowMs - baseAt else base
    }

    private companion object {
        const val ASK_MS = 200L
        const val JUMP_MS = 600L
        const val STALL_MS = 1_500L
    }
}

@Composable
private fun TimedLyrics(state: MusicPlayerState, lyrics: SongLyrics, wordByWord: Boolean) {
    val words = wordByWord && lyrics.hasWords
    val position = rememberSongPosition(state, words)
    val current by remember(lyrics) { derivedStateOf { lyrics.lineAt(position.value + LEAD_MS) } }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = current.coerceAtLeast(0))
    var following by remember { mutableStateOf(false) }
    var browsing by remember { mutableStateOf(false) }
    LaunchedEffect(list) {
        snapshotFlow { list.isScrollInProgress && !following }.collectLatest { byHand ->
            if (byHand) browsing = true else if (browsing) { delay(BROWSE_MS); browsing = false }
        }
    }
    LaunchedEffect(lyrics) {
        // collectLatest waits for the last scroll to be over before the next, so [following] is never mixed up.
        snapshotFlow { current.takeUnless { browsing } }.collectLatest { line ->
            if (line == null) return@collectLatest
            following = true
            try { list.animateScrollToItem(line.coerceAtLeast(0)) } finally { following = false }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Room above and below, so that the line being sung is a third of the way down, the first and last one too.
        LazyColumn(
            Modifier.fillMaxSize().fadingEdges(), state = list,
            contentPadding = PaddingValues(top = maxHeight * 0.3f, bottom = maxHeight * 0.6f),
        ) {
            itemsIndexed(lyrics.lines) { index, line ->
                LyricRow(line, index == current, lyrics.lines.getOrNull(index + 1)?.startMs, position, words) {
                    MusicPlayer.seekTo(line.startMs)
                    browsing = false
                }
            }
        }
    }
}

/** Lines fade away at the top and bottom instead of being cut through. */
private fun Modifier.fadingEdges(): Modifier = graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
    drawContent()
    val edge = (28.dp.toPx() / size.height).coerceIn(0f, 0.5f)
    drawRect(
        Brush.verticalGradient(0f to Color.Transparent, edge to Color.Black, 1f - edge to Color.Black, 1f to Color.Transparent),
        blendMode = BlendMode.DstIn,
    )
}

@Composable
private fun LyricRow(line: LyricLine, active: Boolean, nextStartMs: Long?, position: State<Long>, words: Boolean, onClick: () -> Unit) {
    val bright = MaterialTheme.oboy.colors.textPrimary
    val dim = bright.copy(alpha = 0.38f)
    val byWord = active && words && line.words.isNotEmpty()
    val color by animateColorAsState(if (active && !byWord) bright else dim)
    var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }
    // Going to a line is for fingers and the mouse. The remote has the slider, and a highlight in a list
    // that keeps moving would be hard to follow.
    val tap = if (DeviceMode.isTv) Modifier else Modifier.clip(RoundedCornerShape(12.dp)).clickable(
        interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Play from here", onClick = onClick,
    )
    Text(
        line.text,
        Modifier.fillMaxWidth().then(tap).padding(vertical = 10.dp).then(
            if (!byWord) Modifier else Modifier.drawWithContent {
                drawContent()
                layout?.let { drawSung(it, line.sungAt(position.value, nextStartMs), bright) }
            },
        ),
        color = if (byWord) dim else color, onTextLayout = { layout = it },
        style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
    )
}

/** How many letters of this line are sung at [positionMs], with a part of a letter for a word halfway through. */
internal fun LyricLine.sungAt(positionMs: Long, nextStartMs: Long?): Float {
    var letters = 0
    words.forEachIndexed { i, word ->
        if (positionMs < word.startMs) return letters.toFloat()
        val end = (word.endMs ?: words.getOrNull(i + 1)?.startMs ?: endMs ?: minOf(nextStartMs ?: Long.MAX_VALUE, word.startMs + 600))
        if (positionMs < end) {
            val part = (positionMs - word.startMs).toFloat() / (end - word.startMs)
            return letters + part * word.text.trimEnd().length
        }
        letters += word.text.length
    }
    return letters.toFloat()
}

/** Draws the first [letters] of the text again in [color], up to a point inside a letter. */
private fun DrawScope.drawSung(layout: TextLayoutResult, letters: Float, color: Color) {
    if (letters <= 0f) return
    for (row in 0 until layout.lineCount) {
        val start = layout.getLineStart(row)
        val end = layout.getLineEnd(row, visibleEnd = true)
        if (letters <= start) break
        val left = layout.getLineLeft(row)
        val right = layout.getLineRight(row)
        val rightToLeft = layout.getParagraphDirection(start) == ResolvedTextDirection.Rtl
        val edge = if (letters >= end) (if (rightToLeft) left else right) else {
            val letter = letters.toInt()
            val from = layout.getHorizontalPosition(letter, true)
            // The position after a row's last letter is already on the next row.
            val to = if (letter + 1 >= end) (if (rightToLeft) left else right) else layout.getHorizontalPosition(letter + 1, true)
            from + (to - from) * (letters - letter)
        }
        clipRect(
            left = if (rightToLeft) edge else 0f, right = if (rightToLeft) size.width else edge,
            top = layout.getLineTop(row), bottom = layout.getLineBottom(row),
        ) { drawText(layout, color) }
    }
}
