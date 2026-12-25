package tv.oboy.app.features.music

import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import tv.oboy.app.core.build.appUserAgent
import tv.oboy.app.features.addons.httpRequestRaw
import tv.oboy.app.features.servers.ServerStorage
import kotlin.math.abs
import kotlin.time.Clock

/** A sung word. [text] keeps the space after it, so the words of a line put together are the line. */
@Serializable
data class LyricWord(
    @SerialName("t") val text: String,
    @SerialName("s") val startMs: Long,
    @SerialName("e") val endMs: Long? = null,
)

@Serializable
data class LyricLine(
    @SerialName("t") val text: String,
    @SerialName("s") val startMs: Long,
    @SerialName("e") val endMs: Long? = null,
    @SerialName("w") val words: List<LyricWord> = emptyList(),
)

@Serializable
data class SongLyrics(
    /** Lines with their time in the song, in order. Empty when nobody has timed this song. */
    val lines: List<LyricLine> = emptyList(),
    val plain: String = "",
    val instrumental: Boolean = false,
    val source: String = "",
) {
    val hasWords: Boolean get() = lines.any { it.words.isNotEmpty() }
    val isEmpty: Boolean get() = lines.isEmpty() && plain.isBlank() && !instrumental
    val text: String get() = plain.ifBlank { lines.joinToString("\n") { it.text } }

    /** How closely the lyrics can follow the song. */
    internal val detail: Int get() = when {
        hasWords -> 3
        lines.isNotEmpty() -> 2
        plain.isNotBlank() -> 1
        else -> 0
    }

    /** The line being sung at [positionMs], or -1 before the first one. */
    fun lineAt(positionMs: Long): Int = lines.indexOfLast { it.startMs <= positionMs }
}

sealed interface LyricsState {
    data object Loading : LyricsState
    data class Found(val lyrics: SongLyrics) : LyricsState
    /** Nobody has added lyrics for this song. */
    data object Missing : LyricsState
    data object Failed : LyricsState
}

/**
 * Finds lyrics in two databases that anyone can read and add to: LRCLIB, and Unison for songs that LRCLIB
 * has no word timing for. Songs are only looked up when their lyrics are opened or the song is downloaded.
 */
object MusicLyrics {
    private const val KEY = "music.lyrics."
    private const val INDEX_KEY = "music.lyrics"
    private const val KEEP = 150
    private const val GAP_MS = 300L
    /** Lyrics without word timing are looked up again after this long, because people keep adding it. */
    private const val LOOK_AGAIN_MS = 14L * 24 * 60 * 60 * 1000
    /** Another recording's timing is no use when it is this much longer or shorter. */
    private const val MAX_GAP_SEC = 4

    @Serializable
    private data class Saved(val lyrics: SongLyrics, val atMs: Long)

    private class Unreachable : Exception()

    private val requests = Mutex()
    private val index = ListSerializer(String.serializer())
    /** Songs without lyrics, so that going back and forth doesn't ask again and again. */
    private val missing = mutableSetOf<String>()

    private fun now() = Clock.System.now().toEpochMilliseconds()

    private fun saved(track: MusicTrack): Saved? = ServerStorage.read(KEY + track.key)
        ?.let { runCatching { musicJson.decodeFromString(Saved.serializer(), it) }.getOrNull() }

    private fun save(track: MusicTrack, lyrics: SongLyrics) {
        ServerStorage.write(KEY + track.key, musicJson.encodeToString(Saved.serializer(), Saved(lyrics, now())))
        val known = ServerStorage.read(INDEX_KEY)?.let { runCatching { musicJson.decodeFromString(index, it) }.getOrNull() }.orEmpty()
        var extra = known.size - KEEP
        // The oldest go first, but a downloaded song keeps its lyrics for when there is no connection.
        val kept = (known - track.key).filter { key ->
            val drop = extra > 0 && !MusicDownloads.isSaved(key)
            if (drop) { extra--; ServerStorage.write(KEY + key, null) }
            !drop
        }
        ServerStorage.write(INDEX_KEY, musicJson.encodeToString(index, kept + track.key))
    }

    /** The lyrics of [track], again whenever better ones are found while looking on. */
    fun lyrics(track: MusicTrack): Flow<LyricsState> = flow {
        val saved = saved(track)
        if (saved != null) {
            emit(LyricsState.Found(saved.lyrics))
            if (saved.lyrics.hasWords || saved.lyrics.instrumental || now() - saved.atMs < LOOK_AGAIN_MS) return@flow
        } else {
            if (track.key in missing) { emit(LyricsState.Missing); return@flow }
            emit(LyricsState.Loading)
        }
        var best = saved?.lyrics
        val failed = try {
            search(track) { found ->
                if (found.detail > (best?.detail ?: 0) || (best == null && found.instrumental)) {
                    best = found
                    emit(LyricsState.Found(found))
                }
            }
        } catch (_: Unreachable) {
            true
        }
        val result = best
        when {
            // A lookup that was cut short is done again next time instead of being kept for two weeks.
            result != null -> if (!failed || saved == null) save(track, result)
            failed -> emit(LyricsState.Failed)
            else -> { missing += track.key; emit(LyricsState.Missing) }
        }
    }

    /** Looks the lyrics up now, so that they are there without a connection. */
    internal suspend fun keep(track: MusicTrack) {
        if (saved(track) == null) lyrics(track).collect {}
    }

    /** Hands over what it finds, best last. True when a database couldn't be asked. */
    private suspend fun search(track: MusicTrack, onFound: suspend (SongLyrics) -> Unit): Boolean {
        var failed = false
        var detail = 0
        suspend fun found(lyrics: SongLyrics?) {
            if (lyrics == null || lyrics.isEmpty) return
            detail = maxOf(detail, if (lyrics.instrumental) 3 else lyrics.detail)
            onFound(lyrics)
        }
        suspend fun ask(block: suspend () -> SongLyrics?) {
            if (detail >= 3) return
            try { found(block()) } catch (_: Unreachable) { failed = true }
        }
        ask { lrclibGet(track) }
        ask { lrclibSearch(track) }
        ask { unison(track) }
        return failed
    }

    private fun query(vararg params: Pair<String, String?>): String = params.mapNotNull { (key, value) ->
        value?.takeIf { it.isNotBlank() }?.let { "$key=${it.encodeURLParameter()}" }
    }.joinToString("&")

    private suspend fun lrclibGet(track: MusicTrack): SongLyrics? {
        val duration = track.durationSec.takeIf { it in 1..3600 }?.toString()
        val answer = get("https://lrclib.net/api/get?" + query("track_name" to track.title, "artist_name" to track.artist, "duration" to duration))
        return (answer as? JsonObject)?.let { fromLrclib(track, it) }
    }

    private suspend fun lrclibSearch(track: MusicTrack): SongLyrics? {
        val artist = track.artist.substringBefore(',').substringBefore(" feat").trim()
        val answer = get("https://lrclib.net/api/search?" + query("track_name" to MusicMatcher.searchTitle(track.title), "artist_name" to artist))
        return best(track, (answer as? JsonArray)?.filterIsInstance<JsonObject>().orEmpty())
    }

    /** The search result that is the same recording and follows it most closely. */
    internal fun best(track: MusicTrack, results: List<JsonObject>): SongLyrics? = results.mapNotNull { o ->
        val hit = MusicTrack(
            source = "", id = "", title = o.text("trackName", "name").orEmpty(), artist = o.text("artistName").orEmpty(),
            album = o.text("albumName").orEmpty(), durationSec = o.number("duration")?.toInt() ?: 0,
        )
        val score = MusicMatcher.score(track, hit)
        if (score == 0) null else fromLrclib(track, o)?.let { it to score }
    }.sortedWith(compareByDescending<Pair<SongLyrics, Int>> { it.first.detail }.thenByDescending { it.second }).firstOrNull()?.first

    internal fun fromLrclib(track: MusicTrack, o: JsonObject): SongLyrics? {
        val file = o.text("lyricsfile")?.let { runCatching { LyricsFormats.lyricsfile(it) }.getOrNull() }
        val lines = file?.lines?.takeIf { it.isNotEmpty() } ?: LyricsFormats.lrc(o.text("syncedLyrics").orEmpty())
        val instrumental = o.flag("instrumental") || file?.instrumental == true
        return SongLyrics(
            lines = lines.takeIf { sameLength(track, o.number("duration")) }.orEmpty(),
            plain = o.text("plainLyrics") ?: file?.plain?.takeIf { it.isNotBlank() } ?: lines.joinToString("\n") { it.text },
            instrumental = instrumental && lines.isEmpty(),
            source = "LRCLIB",
        ).takeUnless { it.isEmpty }
    }

    private fun sameLength(track: MusicTrack, seconds: Double?): Boolean =
        track.durationSec <= 0 || seconds == null || seconds <= 0 || abs(track.durationSec - seconds) <= MAX_GAP_SEC

    private suspend fun unison(track: MusicTrack): SongLyrics? {
        val duration = track.durationSec.takeIf { it > 0 }?.toString()
        val answer = get(
            "https://unison.boidu.dev/lyrics?" + query("song" to track.title, "artist" to track.artist, "album" to track.album, "duration" to duration),
        )
        return (answer as? JsonObject)?.obj("data")?.let { fromUnison(track, it) }
    }

    internal fun fromUnison(track: MusicTrack, data: JsonObject): SongLyrics? {
        val hit = MusicTrack(
            source = "", id = "", title = data.text("song") ?: return null, artist = data.text("artist").orEmpty(),
            durationSec = data.number("duration")?.toInt() ?: 0,
        )
        if (MusicMatcher.score(track, hit) == 0 || !sameLength(track, data.number("duration"))) return null
        val text = data.text("lyrics") ?: return null
        val lines = if (data.text("format").equals("ttml", ignoreCase = true)) LyricsFormats.ttml(text) else LyricsFormats.lrc(text)
        val plain = if (lines.isNotEmpty()) lines.joinToString("\n") { it.text } else text.takeUnless { it.startsWith("<") }.orEmpty()
        return SongLyrics(lines = lines, plain = plain, source = "Unison").takeUnless { it.isEmpty }
    }

    /** Null when the database doesn't have it. */
    private suspend fun get(url: String): JsonElement? = requests.withLock {
        var response = request(url)
        if (response.status == 429 || response.status == 503) {
            val wait = response.headers.entries.firstOrNull { it.key.equals("Retry-After", true) }?.value?.trim()?.toLongOrNull() ?: 3
            if (wait > 10) throw Unreachable()
            delay(wait.coerceAtLeast(1) * 1000)
            response = request(url)
        }
        delay(GAP_MS)
        when (response.status) {
            in 200..299 -> runCatching { musicJson.parseToJsonElement(response.body) }.getOrNull() ?: throw Unreachable()
            400, 404 -> null
            else -> throw Unreachable()
        }
    }

    private suspend fun request(url: String) = try {
        httpRequestRaw("GET", url, mapOf("Accept" to "application/json", "User-Agent" to appUserAgent), "", maxResponseBodyBytes = 4 * 1024 * 1024)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        throw Unreachable()
    }
}
