package tv.oboy.app.features.music

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock

enum class MusicRepeat { OFF, ALL, ONE }

data class MusicPlayerState(
    val queue: List<MusicTrack> = emptyList(),
    val index: Int = -1,
    val playing: Boolean = false,
    /** Looking for the song on the addons, or waiting for its sound to arrive. */
    val loading: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeat: MusicRepeat = MusicRepeat.OFF,
    val stream: MusicStream? = null,
    val error: String? = null,
    val needsAddon: Boolean = false,
    val sleepAtMs: Long? = null,
    val sleepAfterTrack: Boolean = false,
) {
    val track: MusicTrack? get() = queue.getOrNull(index)
    val hasNext: Boolean get() = index < queue.lastIndex || (repeat == MusicRepeat.ALL && queue.isNotEmpty())
}

/** The music queue. It lives outside the screens, so songs go on while other pages are open. */
object MusicPlayer : MusicEngineListener {
    private const val MAX_FAILURES_IN_A_ROW = 3
    private const val PREPARE_NEXT_BEFORE_END_MS = 30_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _state = MutableStateFlow(MusicPlayerState())
    val state: StateFlow<MusicPlayerState> = _state.asStateFlow()

    private var engine: MusicEngine? = null
    private var loadJob: Job? = null
    private var ticker: Job? = null
    private var failures = 0
    /** Addons whose link failed for the current song. */
    private val failedAddons = mutableSetOf<String>()
    /** The order before shuffling, to go back to. */
    private var unshuffled: List<MusicTrack>? = null
    private var prepared: Pair<String, MusicStream>? = null
    private var prepareJob: Job? = null

    private fun engine(): MusicEngine = engine ?: createMusicEngine(this).also { engine = it }

    fun play(tracks: List<MusicTrack>, startIndex: Int = 0, shuffle: Boolean = false) {
        if (tracks.isEmpty()) return
        val start = startIndex.coerceIn(tracks.indices)
        failures = 0
        unshuffled = if (shuffle) tracks else null
        val queue = if (shuffle) listOf(tracks[start]) + (tracks.filterIndexed { i, _ -> i != start }).shuffled() else tracks
        _state.update { it.copy(queue = queue, shuffle = shuffle) }
        loadAt(if (shuffle) 0 else start)
    }

    fun playNext(track: MusicTrack) = insert(track, _state.value.index + 1)
    fun addToQueue(track: MusicTrack) = insert(track, _state.value.queue.size)

    private fun insert(track: MusicTrack, at: Int) {
        if (_state.value.track == null) return play(listOf(track))
        unshuffled = unshuffled?.plus(track)
        _state.update { s -> s.copy(queue = s.queue.toMutableList().also { it.add(at.coerceIn(0, it.size), track) }) }
    }

    fun jumpTo(index: Int) {
        if (index !in _state.value.queue.indices) return
        failures = 0
        loadAt(index)
    }

    fun removeAt(index: Int) {
        val s = _state.value
        if (index !in s.queue.indices || index == s.index) return
        unshuffled = unshuffled?.minus(s.queue[index])
        _state.update { it.copy(queue = it.queue.filterIndexed { i, _ -> i != index }, index = if (index < it.index) it.index - 1 else it.index) }
    }

    fun toggle() { if (_state.value.playing) pause() else resume() }

    fun pause() {
        if (_state.value.track == null) return
        // Pausing while a song is still being looked for stops it from starting later.
        if (loadJob?.isActive == true) {
            loadJob?.cancel()
            _state.update { it.copy(loading = false) }
        }
        engine?.pause()
    }

    /** Stops the sound when a film or channel opens; the queue stays. */
    fun yieldToVideo() {
        if (_state.value.track == null) return
        pause()
        engine?.yieldToVideo()
    }

    fun resume() {
        val s = _state.value
        if (s.track == null) return
        if (s.stream == null || s.error != null) { failures = 0; loadAt(s.index) } else engine().play()
    }

    fun seekTo(positionMs: Long) {
        engine?.seekTo(positionMs)
        _state.update { it.copy(positionMs = positionMs) }
    }

    fun next() { failures = 0; advance() }

    private fun advance() {
        val s = _state.value
        when {
            s.index < s.queue.lastIndex -> loadAt(s.index + 1)
            s.repeat == MusicRepeat.ALL && s.queue.isNotEmpty() -> loadAt(0)
            else -> continueWithSimilar()
        }
    }

    fun previous() {
        val s = _state.value
        val position = engine?.positionMs ?: 0
        if (position > 4_000 || s.index <= 0) seekTo(0) else { failures = 0; loadAt(s.index - 1) }
    }

    fun toggleShuffle() {
        val s = _state.value
        val current = s.track ?: return
        if (s.shuffle) {
            val order = unshuffled ?: s.queue
            unshuffled = null
            _state.update { it.copy(queue = order, index = order.indexOf(current).coerceAtLeast(0), shuffle = false) }
        } else {
            unshuffled = s.queue
            _state.update { it.copy(queue = s.queue.take(s.index + 1) + s.queue.drop(s.index + 1).shuffled(), shuffle = true) }
        }
    }

    fun cycleRepeat() = _state.update { it.copy(repeat = MusicRepeat.entries[(it.repeat.ordinal + 1) % MusicRepeat.entries.size]) }

    /** Stops after [minutes]; 0 stops at the end of the song and null turns the timer off. */
    fun setSleepTimer(minutes: Int?) = _state.update {
        it.copy(
            sleepAtMs = minutes?.takeIf { m -> m > 0 }?.let { m -> now() + m * 60_000L },
            sleepAfterTrack = minutes == 0,
        )
    }

    /** Ends the music and closes the player. */
    fun close() {
        loadJob?.cancel(); ticker?.cancel(); prepareJob?.cancel()
        engine?.stop()
        prepared = null; unshuffled = null; failures = 0
        _state.update { MusicPlayerState(repeat = it.repeat) }
    }

    private fun now() = Clock.System.now().toEpochMilliseconds()

    private fun loadAt(index: Int, retrying: Boolean = false) {
        val track = _state.value.queue.getOrNull(index) ?: return
        if (!retrying) failedAddons.clear()
        loadJob?.cancel()
        engine?.pause()
        _state.update {
            it.copy(
                index = index, loading = true, playing = false, positionMs = 0, durationMs = track.durationSec * 1000L,
                stream = null, error = null, needsAddon = false,
            )
        }
        loadJob = scope.launch {
            val stream = prepared?.takeIf { it.first == track.key && !retrying }?.second ?: findStream(track)
            prepared = null
            if (stream == null) {
                fail(track)
                return@launch
            }
            _state.update { it.copy(stream = stream) }
            engine().load(stream, track)
            if (!retrying) MusicLibrary.addRecent(track)
            startTicker()
        }
    }

    private suspend fun findStream(track: MusicTrack): MusicStream? {
        MusicAddons.resolve(track, failedAddons)?.let { return it }
        if (!MusicPreferences.settings.value.playPreviews || CATALOGUE_SOURCE in failedAddons) return null
        val url = track.previewUrl ?: attempt { MusicCatalogue.preview(track) }.getOrNull() ?: return null
        return MusicStream(url = url, sourceName = "30-second sample", addonId = CATALOGUE_SOURCE, isPreview = true)
    }

    private fun fail(track: MusicTrack) {
        failures++
        val noAddon = MusicAddons.enabled().isEmpty()
        val message = if (noAddon) "Add a music addon to play \"${track.title}\"." else "None of your music addons could play \"${track.title}\"."
        engine?.stop()
        _state.update { it.copy(loading = false, playing = false, error = message, needsAddon = noAddon) }
        val hasNext = _state.value.index < _state.value.queue.lastIndex
        if (!noAddon && hasNext && failures < MAX_FAILURES_IN_A_ROW) {
            loadJob = scope.launch {
                delay(2_000)
                advance()
            }
        }
    }

    private fun continueWithSimilar() {
        val s = _state.value
        val last = s.track ?: return
        val settings = MusicPreferences.settings.value
        if (!settings.autoplaySimilar || !settings.showCatalogue) {
            engine?.pause()
            seekTo(0)
            return
        }
        loadJob?.cancel()
        _state.update { it.copy(loading = true) }
        loadJob = scope.launch {
            val known = s.queue.map { it.key }.toSet()
            val more = attempt { MusicCatalogue.similar(last) }.getOrDefault(emptyList()).filter { it.key !in known }
            if (more.isEmpty()) {
                _state.update { it.copy(loading = false, playing = false) }
                return@launch
            }
            unshuffled = unshuffled?.plus(more)
            _state.update { it.copy(queue = it.queue + more) }
            loadAt(s.index + 1)
        }
    }

    private fun startTicker() {
        if (ticker?.isActive == true) return
        ticker = scope.launch {
            while (true) {
                delay(500)
                val e = engine ?: continue
                val s = _state.value
                if (s.sleepAtMs != null && now() >= s.sleepAtMs) {
                    pause()
                    _state.update { it.copy(sleepAtMs = null) }
                }
                if (!s.playing) continue
                val duration = e.durationMs.takeIf { it > 0 } ?: s.durationMs
                _state.update { it.copy(positionMs = e.positionMs, durationMs = duration) }
                if (duration > 0 && duration - e.positionMs < PREPARE_NEXT_BEFORE_END_MS) prepareNext()
            }
        }
    }

    /** Looks up the next song before this one ends, so there is no long silence between them. */
    private fun prepareNext() {
        val s = _state.value
        val next = s.queue.getOrNull(s.index + 1) ?: return
        if (s.repeat == MusicRepeat.ONE || prepared?.first == next.key || prepareJob?.isActive == true) return
        prepareJob = scope.launch {
            // A miss is asked again when the song starts, so wait before trying once more here.
            val stream = MusicAddons.resolve(next)
            if (stream != null) prepared = next.key to stream else delay(PREPARE_NEXT_BEFORE_END_MS)
        }
    }

    override fun onPlaying(playing: Boolean) { scope.launch { _state.update {
        val on = playing && it.track != null
        it.copy(playing = on, loading = it.loading && !(on && it.stream != null))
    } } }

    override fun onBuffering(buffering: Boolean) {
        scope.launch { if (loadJob?.isActive != true) _state.update { it.copy(loading = buffering && it.stream != null) } }
    }

    override fun onEnded() {
        scope.launch {
            val s = _state.value
            if (s.loading && s.stream == null) return@launch
            failures = 0
            when {
                s.sleepAfterTrack -> {
                    _state.update { it.copy(sleepAfterTrack = false, playing = false) }
                    engine?.pause()
                    seekTo(0)
                }
                s.repeat == MusicRepeat.ONE -> { seekTo(0); engine().play() }
                else -> advance()
            }
        }
    }

    override fun onError(message: String) {
        scope.launch {
            val s = _state.value
            // The failed link's addon is left out and the others are asked.
            s.stream?.addonId?.let(failedAddons::add) ?: return@launch
            loadAt(s.index, retrying = true)
        }
    }

    override fun onNext() { scope.launch { next() } }
    override fun onPrevious() { scope.launch { previous() } }
}
