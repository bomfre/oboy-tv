package tv.oboy.app.features.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.text.font.FontFamily
import tv.oboy.app.desktop.DesktopContext
import java.io.File
import java.util.Locale

@Composable
actual fun LockPlayerToLandscape() {}

@Composable
actual fun FullscreenPlayerDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    content()
}

@Composable
actual fun HidePlayerSystemBars() {}

@Composable
actual fun EnterImmersivePlayerMode(keepScreenAwake: Boolean) {
    androidx.compose.runtime.DisposableEffect(Unit) {
        tv.oboy.app.desktop.DesktopWindowState.playerOpen.value = true
        onDispose { tv.oboy.app.desktop.DesktopWindowState.playerOpen.value = false }
    }
}

@Composable
actual fun ManagePlayerPictureInPicture(isPlaying: Boolean, videoSize: IntSize) {}

@Composable
actual fun rememberIsInPictureInPicture(): Boolean = false

@Composable
internal actual fun rememberAudioOutputKey(enabled: Boolean): String? = null

@Composable
internal actual fun rememberPlatformPlayerGestureController(): PlayerGestureController? = DesktopAudio.controller

/** Volume of the desktop player (VLC), kept between videos and app starts. */
internal object DesktopAudio {
    private const val KEY = "player.desktop.volume"
    @Volatile var player: uk.co.caprica.vlcj.player.base.MediaPlayer? = null
    var volume: Int = runCatching { tv.oboy.app.features.servers.ServerStorage.read(KEY)?.toInt() }.getOrNull()?.coerceIn(0, 100) ?: 100
        private set
    var muted = false
        private set

    /** Sets VLC's volume to ours; VLC forgets it whenever a new stream starts. */
    fun apply() {
        val p = player ?: return
        val target = if (muted) 0 else volume
        runCatching { if (p.audio().volume() != target) p.audio().setVolume(target) }
    }

    fun set(level: Int) {
        volume = level.coerceIn(0, 100)
        muted = false
        apply()
        runCatching { tv.oboy.app.features.servers.ServerStorage.write(KEY, volume.toString()) }
    }

    fun toggleMute() { muted = !muted; apply() }

    val controller = object : PlayerGestureController {
        override fun currentBrightness(): Float? = null
        override fun setBrightness(level: Float): Float? = null
        override fun currentVolume(): PlayerAudioLevel = PlayerAudioLevel(if (muted) 0f else volume / 100f, muted)
        override fun setVolume(level: Float): PlayerAudioLevel? {
            if (!level.isFinite()) return null
            set(kotlin.math.round(level.coerceIn(0f, 1f) * 100f).toInt())
            return currentVolume()
        }
    }
}

internal actual object DeviceLanguagePreferences {
    actual fun preferredLanguageCodes(): List<String> = listOf(Locale.getDefault().language).filter { it.isNotBlank() }
}

internal actual object SubtitleFontStorage {
    private val dir get() = File(DesktopContext.filesDir, "subtitle_fonts").apply { mkdirs() }
    actual fun defaultFamily(): FontFamily = FontFamily.SansSerif
    actual fun read(name: String): ByteArray? = File(dir, name).takeIf { it.isFile }?.readBytes()
    actual fun write(name: String, bytes: ByteArray) { File(dir, name).writeBytes(bytes) }
    actual fun remove(name: String) { File(dir, name).delete() }
    actual fun fontFamily(id: String): FontFamily? = null
    actual fun lineHeightEm(id: String): Float? = read(id)?.let(::subtitleFontLineHeightEm)
}

@Composable
internal actual fun rememberSubtitleFontImporter(onResult: (Result<SubtitleFont>) -> Unit): () -> Unit = {
    onResult(Result.failure(UnsupportedOperationException("Custom subtitle fonts come to the computer version later.")))
}

internal actual object ExternalPlayerPlatform {
    private val candidates: List<Pair<ExternalPlayerApp, List<String>>> by lazy {
        val mac = System.getProperty("os.name").orEmpty().lowercase().contains("mac")
        val win = System.getProperty("os.name").orEmpty().lowercase().contains("win")
        buildList {
            if (mac) {
                add(ExternalPlayerApp("vlc", "VLC") to listOf("/Applications/VLC.app/Contents/MacOS/VLC"))
                add(ExternalPlayerApp("iina", "IINA") to listOf("/Applications/IINA.app/Contents/MacOS/iina-cli"))
                add(ExternalPlayerApp("mpv", "mpv") to listOf("/Applications/mpv.app/Contents/MacOS/mpv", "/opt/homebrew/bin/mpv", "/usr/local/bin/mpv"))
            } else if (win) {
                val pf = listOfNotNull(System.getenv("ProgramFiles"), System.getenv("ProgramFiles(x86)"))
                add(ExternalPlayerApp("vlc", "VLC") to pf.map { "$it\\VideoLAN\\VLC\\vlc.exe" })
                add(ExternalPlayerApp("mpc", "MPC-HC") to pf.map { "$it\\MPC-HC\\mpc-hc64.exe" })
                add(ExternalPlayerApp("potplayer", "PotPlayer") to pf.map { "$it\\DAUM\\PotPlayer\\PotPlayerMini64.exe" })
            } else {
                add(ExternalPlayerApp("vlc", "VLC") to listOf("/usr/bin/vlc", "/snap/bin/vlc"))
                add(ExternalPlayerApp("mpv", "mpv") to listOf("/usr/bin/mpv"))
            }
        }
    }

    private fun executable(id: String?): Pair<ExternalPlayerApp, String>? =
        candidates.filter { id == null || it.first.id == id }
            .firstNotNullOfOrNull { (app, paths) -> paths.firstOrNull { File(it).canExecute() }?.let { app to it } }

    actual fun defaultPlayerId(): String? = executable(null)?.first?.id
    actual fun availablePlayers(): List<ExternalPlayerApp> = candidates.mapNotNull { (app, _) -> executable(app.id)?.first }

    actual fun open(request: ExternalPlayerPlaybackRequest, playerId: String?): ExternalPlayerOpenResult {
        val (app, exe) = executable(playerId) ?: executable(null) ?: return ExternalPlayerOpenResult.NoPlayerAvailable
        val args = mutableListOf(exe)
        val ua = request.sourceHeaders.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value
        when (app.id) {
            "vlc" -> { ua?.let { args += "--http-user-agent=$it" }; if (request.resumePositionMs > 0) args += "--start-time=${request.resumePositionMs / 1000}" }
            "mpv", "iina" -> { ua?.let { args += "--user-agent=$it" }; if (request.resumePositionMs > 0) args += "--start=${request.resumePositionMs / 1000}" }
        }
        args += request.sourceUrl
        return runCatching { ProcessBuilder(args).start(); ExternalPlayerOpenResult.Opened }.getOrDefault(ExternalPlayerOpenResult.Failed)
    }

    actual fun buildIntent(request: ExternalPlayerPlaybackRequest, playerId: String?): ExternalPlayerIntentResult =
        ExternalPlayerIntentResult.Success(request to playerId)
}

@Composable
actual fun rememberExternalPlayerLauncher(
    onResult: (ExternalPlaybackResult?) -> Unit,
): (ExternalPlayerIntentResult.Success) -> Boolean = { success ->
    @Suppress("UNCHECKED_CAST")
    val (request, id) = success.intent as Pair<ExternalPlayerPlaybackRequest, String?>
    ExternalPlayerPlatform.open(request, id) == ExternalPlayerOpenResult.Opened
}
