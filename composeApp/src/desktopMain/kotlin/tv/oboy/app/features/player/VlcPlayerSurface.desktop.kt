package tv.oboy.app.features.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalUriHandler
import kotlinx.coroutines.delay
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery
import uk.co.caprica.vlcj.media.Media
import uk.co.caprica.vlcj.media.MediaEventAdapter
import uk.co.caprica.vlcj.media.MediaParsedStatus
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter
import uk.co.caprica.vlcj.player.embedded.EmbeddedMediaPlayer
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormat
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormatCallbackAdapter
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.RenderCallback
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.format.RV32BufferFormat
import java.nio.ByteBuffer

/** libVLC, found once: the installed VLC app, or one bundled next to Oboy TV. */
internal object Vlc {
    val available: Boolean by lazy {
        System.getProperty("oboy.vlc.path")?.let { System.setProperty("jna.library.path", it) }
        runCatching { NativeDiscovery().discover() }.getOrDefault(false)
    }
    val factory: MediaPlayerFactory by lazy { MediaPlayerFactory("--no-video-title-show", "--quiet") }

    /** Java writes the address of a file as file:/path, which VLC doesn't open; it needs file:///path. */
    fun address(url: String): String = url.replace(Regex("^file:/(?!/)"), "file:///")
}

/** Frames from VLC, copied into a buffer Compose draws. */
private class FrameSink {
    @Volatile var width = 0
    @Volatile var height = 0
    @Volatile var pixels: ByteArray = ByteArray(0)
    private val lock = Any()
    var frames by mutableIntStateOf(0)

    val formatCallback = object : BufferFormatCallbackAdapter() {
        override fun getBufferFormat(sourceWidth: Int, sourceHeight: Int): BufferFormat {
            synchronized(lock) {
                width = sourceWidth; height = sourceHeight
                pixels = ByteArray(sourceWidth * sourceHeight * 4)
            }
            return RV32BufferFormat(sourceWidth, sourceHeight)
        }
    }

    val renderCallback = RenderCallback { _: MediaPlayer, buffers: Array<ByteBuffer>, _: BufferFormat ->
        val buffer = buffers.firstOrNull() ?: return@RenderCallback
        synchronized(lock) {
            buffer.rewind()
            val n = minOf(buffer.remaining(), pixels.size)
            buffer.get(pixels, 0, n)
        }
        frames++
    }

    fun image(): Image? = synchronized(lock) {
        if (width <= 0 || height <= 0) return null
        Image.makeRaster(ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.OPAQUE), pixels, width * 4)
    }
}

private class VlcController(private val player: EmbeddedMediaPlayer, private val reload: () -> Unit) : PlayerEngineController {
    override val playbackEngine: AndroidPlaybackEngine? = null
    private var externalSubtitle = false

    override fun play() { player.controls().play() }
    override fun pause() { player.controls().setPause(true) }
    override fun seekTo(positionMs: Long) { player.controls().setTime(positionMs.coerceAtLeast(0)) }
    override fun seekBy(offsetMs: Long) { player.controls().skipTime(offsetMs) }
    override fun retry() = reload()
    override fun setPlaybackSpeed(speed: Float) { player.controls().setRate(speed) }
    override fun setMuted(muted: Boolean) { player.audio().setMute(muted) }

    override fun getAudioTracks(): List<AudioTrack> {
        val current = player.audio().track()
        return player.audio().trackDescriptions().filter { it.id() >= 0 }.mapIndexed { i, t ->
            AudioTrack(
                index = i, id = t.id().toString(), label = t.description() ?: "Track ${i + 1}",
                language = trackLanguage(t.id(), audio = true), isSelected = t.id() == current,
            )
        }
    }

    override fun getSubtitleTracks(): List<SubtitleTrack> {
        val current = player.subpictures().track()
        return player.subpictures().trackDescriptions().filter { it.id() >= 0 }.mapIndexed { i, t ->
            SubtitleTrack(
                index = i, id = t.id().toString(), label = t.description() ?: "Subtitle ${i + 1}",
                language = trackLanguage(t.id(), audio = false), isSelected = t.id() == current,
            )
        }
    }

    override fun applyAudioLanguagePreferences(languages: List<String>) {}

    /** The language VLC read from the file for a track, when it has one. */
    private fun trackLanguage(id: Int, audio: Boolean): String? = runCatching {
        val info = player.media().info()
        val tracks = if (audio) info.audioTracks() else info.textTracks()
        tracks.firstOrNull { it.id() == id }?.language()?.takeIf { it.isNotBlank() && it != "und" }
    }.getOrNull()

    override fun selectAudioTrack(index: Int) {
        player.audio().trackDescriptions().filter { it.id() >= 0 }.getOrNull(index)?.let { player.audio().setTrack(it.id()) }
    }

    override fun selectSubtitleTrack(index: Int) {
        if (index < 0) { player.subpictures().setTrack(-1); return }
        player.subpictures().trackDescriptions().filter { it.id() >= 0 }.getOrNull(index)?.let { player.subpictures().setTrack(it.id()) }
    }

    override fun setSubtitleUri(url: String) {
        externalSubtitle = true
        player.subpictures().setSubTitleUri(Vlc.address(url))
    }

    override fun clearExternalSubtitle() {
        if (externalSubtitle) player.subpictures().setTrack(-1)
        externalSubtitle = false
    }

    override fun clearExternalSubtitleAndSelect(trackIndex: Int) {
        clearExternalSubtitle()
        selectSubtitleTrack(trackIndex)
    }

    override suspend fun getMediaInfo(): PlayerMediaInfo = runCatching {
        val info = player.media().info()
        val video = info.videoTracks().firstOrNull { it.width() > 0 } ?: info.videoTracks().firstOrNull()
        val currentAudio = player.audio().track()
        val audio = info.audioTracks().firstOrNull { it.id() == currentAudio } ?: info.audioTracks().firstOrNull()
        PlayerMediaInfo(
            videoCodec = video?.let { vlcCodecLabel(it.codecName()) ?: it.codecDescription() },
            videoWidth = video?.width()?.takeIf { it > 0 },
            videoHeight = video?.height()?.takeIf { it > 0 },
            videoFrameRate = video?.takeIf { it.frameRateBase() > 0 && it.frameRate() > 0 }
                ?.let { it.frameRate().toFloat() / it.frameRateBase() },
            videoBitrate = video?.bitRate()?.takeIf { it > 0 },
            audioCodec = audio?.let { vlcCodecLabel(it.codecName()) ?: it.codecDescription() },
            audioChannels = audio?.channels()?.takeIf { it > 0 },
            audioSampleRate = audio?.rate()?.takeIf { it > 0 },
        )
    }.getOrDefault(PlayerMediaInfo())

    override fun setSubtitleDelayMs(delayMs: Int) { player.subpictures().setDelay(delayMs * 1000L) }
    override val supportsAudioDelay: Boolean get() = true
    override fun setAudioDelayMs(delayMs: Int) { player.audio().setDelay(delayMs * 1000L) }
}

@Composable
actual fun PlatformPlayerSurface(
    sourceUrl: String,
    sourceAudioUrl: String?,
    sourceHeaders: Map<String, String>,
    sourceResponseHeaders: Map<String, String>,
    clearKeys: String?,
    externalSubtitles: List<tv.oboy.app.features.streams.StreamSubtitle>,
    streamType: String?,
    useYoutubeChunkedPlayback: Boolean,
    modifier: Modifier,
    playWhenReady: Boolean,
    initialPositionMs: Long?,
    initialProgressFraction: Float?,
    initialPositionRequestKey: String?,
    resizeMode: PlayerResizeMode,
    playbackEngine: AndroidPlaybackEngine?,
    useNativeController: Boolean,
    onInitialPositionHandled: (key: String, handled: Boolean) -> Unit,
    onControllerReady: (PlayerEngineController) -> Unit,
    onSnapshot: (PlayerPlaybackSnapshot) -> Unit,
    onError: (String?) -> Unit,
) {
    if (!Vlc.available) {
        VlcMissing(modifier)
        LaunchedEffect(Unit) { onError("VLC media player is needed to play video on this computer.") }
        return
    }
    val sink = remember { FrameSink() }
    val player = remember {
        Vlc.factory.mediaPlayers().newEmbeddedMediaPlayer().also { p ->
            p.videoSurface().set(Vlc.factory.videoSurfaces().newVideoSurface(sink.formatCallback, sink.renderCallback, true))
        }
    }
    var ended by remember { androidx.compose.runtime.mutableStateOf(false) }

    fun options(): Array<String> = buildList {
        val headers = sanitizePlaybackHeaders(sourceHeaders)
        headers.entries.firstOrNull { it.key.equals("User-Agent", true) }?.let { add(":http-user-agent=${it.value}") }
        headers.entries.firstOrNull { it.key.equals("Referer", true) }?.let { add(":http-referrer=${it.value}") }
        add(":network-caching=1500")
        sourceAudioUrl?.takeIf { it.isNotBlank() }?.let { add(":input-slave=$it") }
        val startMs = initialPositionMs ?: 0L
        if (startMs > 0) add(":start-time=${startMs / 1000.0}")
    }.toTypedArray()

    fun load() {
        ended = false
        if (playWhenReady) player.media().play(Vlc.address(sourceUrl), *options()) else player.media().prepare(Vlc.address(sourceUrl), *options())
        externalSubtitles.firstOrNull()?.url?.let { url -> runCatching { player.subpictures().setSubTitleUri(url) } }
    }

    DisposableEffect(player) {
        val listener = object : MediaPlayerEventAdapter() {
            override fun error(mediaPlayer: MediaPlayer) { onError("This stream couldn't be played.") }
            override fun finished(mediaPlayer: MediaPlayer) { ended = true }
            override fun playing(mediaPlayer: MediaPlayer) { DesktopAudio.apply() }
        }
        player.events().addMediaPlayerEventListener(listener)
        DesktopAudio.player = player
        onDispose {
            if (DesktopAudio.player === player) DesktopAudio.player = null
            player.events().removeMediaPlayerEventListener(listener)
            runCatching { player.controls().stop() }
            runCatching { player.release() }
        }
    }

    LaunchedEffect(sourceUrl, sourceAudioUrl) {
        load()
        initialPositionRequestKey?.let { onInitialPositionHandled(it, true) }
        onControllerReady(VlcController(player) { load() })
    }

    LaunchedEffect(player) {
        while (true) {
            val status = player.status()
            val length = runCatching { player.status().length() }.getOrDefault(0L).coerceAtLeast(0L)
            onSnapshot(
                PlayerPlaybackSnapshot(
                    isLoading = !status.isPlaying && !ended && runCatching { player.status().state() }.getOrNull()
                        .let { it == uk.co.caprica.vlcj.player.base.State.OPENING || it == uk.co.caprica.vlcj.player.base.State.BUFFERING },
                    isOpening = runCatching { player.status().state() }.getOrNull() == uk.co.caprica.vlcj.player.base.State.OPENING,
                    isPlaying = status.isPlaying,
                    isEnded = ended,
                    durationMs = length,
                    positionMs = status.time().coerceAtLeast(0L),
                    bufferedPositionMs = status.time().coerceAtLeast(0L),
                    playbackSpeed = status.rate(),
                    videoWidth = sink.width,
                    videoHeight = sink.height,
                ),
            )
            if (status.isPlaying) DesktopAudio.apply()
            delay(250)
        }
    }

    Box(modifier.fillMaxSize().background(Color.Black)) {
        Canvas(Modifier.fillMaxSize()) {
            @Suppress("UNUSED_VARIABLE") val tick = sink.frames
            val image = sink.image() ?: return@Canvas
            val iw = image.width.toFloat(); val ih = image.height.toFloat()
            val scale = when (resizeMode) {
                PlayerResizeMode.Fit -> minOf(size.width / iw, size.height / ih)
                else -> maxOf(size.width / iw, size.height / ih)
            }
            val w = iw * scale; val h = ih * scale
            val dst = Rect.makeXYWH((size.width - w) / 2f, (size.height - h) / 2f, w, h)
            drawIntoCanvas { it.nativeCanvas.drawImageRect(image, dst) }
            image.close()
        }
    }
}

@Composable
private fun VlcMissing(modifier: Modifier) {
    val uri = LocalUriHandler.current
    Box(modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Oboy TV plays video with VLC media player.", color = Color.White)
            Text("Install VLC (free), then open this again.", color = Color.White.copy(alpha = 0.7f))
            Button(onClick = { uri.openUri("https://www.videolan.org/vlc/") }) { Text("Get VLC") }
        }
    }
}

private val Int.dp get() = androidx.compose.ui.unit.Dp(this.toFloat())

/** VLC names codecs by their four-letter code; turns the common ones into the names people know. */
private fun vlcCodecLabel(code: String?): String? = when (val c = code?.trim()?.lowercase().orEmpty()) {
    "" -> null
    "h264", "avc1", "x264" -> "AVC"
    "hevc", "h265", "hev1", "hvc1" -> "HEVC"
    "av01" -> "AV1"
    "vp90", "vp09" -> "VP9"
    "vp80" -> "VP8"
    "mpgv", "mp2v" -> "MPEG-2"
    "mp4v" -> "MPEG-4"
    "mp4a" -> "AAC"
    "a52", "ac3", "a52b" -> "AC-3"
    "eac3" -> "E-AC-3"
    "dts" -> "DTS"
    "mpga", "mp3" -> "MP3"
    "opus" -> "Opus"
    "vorb" -> "Vorbis"
    "flac" -> "FLAC"
    "mlp", "trhd" -> "TrueHD"
    else -> if (c.startsWith("s16") || c.startsWith("s24") || c.startsWith("f32") || c.startsWith("araw")) "PCM" else c.uppercase()
}
