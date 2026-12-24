package tv.oboy.app.features.music

import tv.oboy.app.features.player.Vlc
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter

/** Plays music with VLC, without a picture. */
private class DesktopMusicEngine(private val listener: MusicEngineListener) : MusicEngine {
    private val player: MediaPlayer = Vlc.factory.mediaPlayers().newMediaPlayer()

    init {
        player.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
            override fun opening(mediaPlayer: MediaPlayer) = listener.onBuffering(true)
            override fun playing(mediaPlayer: MediaPlayer) {
                listener.onBuffering(false)
                listener.onPlaying(true)
            }
            override fun paused(mediaPlayer: MediaPlayer) = listener.onPlaying(false)
            override fun stopped(mediaPlayer: MediaPlayer) = listener.onPlaying(false)
            override fun finished(mediaPlayer: MediaPlayer) {
                listener.onPlaying(false)
                listener.onEnded()
            }
            override fun error(mediaPlayer: MediaPlayer) = listener.onError("VLC couldn't play this")
        })
    }

    override fun load(stream: MusicStream, track: MusicTrack) = submit {
        val options = stream.headers.mapNotNull { (key, value) ->
            when (key.lowercase()) {
                "user-agent" -> ":http-user-agent=$value"
                "referer" -> ":http-referrer=$value"
                else -> null
            }
        } + ":no-video"
        player.media().play(Vlc.address(stream.url), *options.toTypedArray())
    }

    override fun play() = submit {
        // VLC can't resume a song that has ended; it has to start it again.
        if (!player.status().isPlayable) player.media().play(player.media().info()?.mrl() ?: return@submit) else player.controls().play()
    }

    override fun pause() = submit { player.controls().setPause(true) }
    override fun stop() = submit { player.controls().stop() }
    override fun seekTo(positionMs: Long) = submit { player.controls().setTime(positionMs) }
    override val positionMs: Long get() = player.status().time().coerceAtLeast(0)
    override val durationMs: Long get() = player.status().length().coerceAtLeast(0)

    /** VLC must not be called from its own event thread, so everything goes through its task queue. */
    private fun submit(block: () -> Unit) = player.submit(block)
}

/** Stands in when VLC is missing, so the reason shows instead of a crash. */
private class NoMusicEngine(private val listener: MusicEngineListener) : MusicEngine {
    override fun load(stream: MusicStream, track: MusicTrack) = listener.onError("VLC is missing")
    override fun play() = Unit
    override fun pause() = Unit
    override fun stop() = Unit
    override fun seekTo(positionMs: Long) = Unit
    override val positionMs: Long = 0
    override val durationMs: Long = 0
}

internal actual fun createMusicEngine(listener: MusicEngineListener): MusicEngine =
    if (Vlc.available) DesktopMusicEngine(listener) else NoMusicEngine(listener)
