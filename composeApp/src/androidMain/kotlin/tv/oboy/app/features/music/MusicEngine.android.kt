package tv.oboy.app.features.music

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture

/**
 * Plays music with ExoPlayer inside a media session, which gives the notification, lock screen and
 * headset buttons and keeps the sound going while the app is in the background.
 */
@OptIn(UnstableApi::class)
internal class AndroidMusicEngine(
    private val context: Context,
    private val listener: MusicEngineListener,
) : MusicEngine {
    private val main = Handler(Looper.getMainLooper())
    private val http = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)
        // Lossless files from a small or far-away server can take much longer than the usual 8 seconds to begin.
        .setConnectTimeoutMs(20_000).setReadTimeoutMs(45_000)
    private val player: ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(context, http)))
        .setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
            /* handleAudioFocus = */ true,
        )
        .setHandleAudioBecomingNoisy(true)
        .setWakeMode(C.WAKE_MODE_NETWORK)
        .setLooper(Looper.getMainLooper())
        .build()
    private var controller: ListenableFuture<MediaController>? = null
    @Volatile private var position = 0L
    @Volatile private var duration = 0L

    init {
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) = listener.onPlaying(isPlaying)
            override fun onPlaybackStateChanged(playbackState: Int) {
                listener.onBuffering(playbackState == Player.STATE_BUFFERING)
                if (playbackState == Player.STATE_ENDED) listener.onEnded()
            }
            override fun onPlayerError(error: PlaybackException) = listener.onError(error.errorCodeName)
        })
        session = MediaSession.Builder(context, QueuePlayer(player, listener)).setId("oboy-music").apply {
            context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { launch ->
                setSessionActivity(
                    android.app.PendingIntent.getActivity(
                        context, 0, launch,
                        android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
                    ),
                )
            }
        }.build()
    }

    override fun load(stream: MusicStream, track: MusicTrack) = onMain {
        val userAgent = stream.headers.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value
        http.setUserAgent(userAgent)
        http.setDefaultRequestProperties(stream.headers.filterKeys { !it.equals("User-Agent", true) })
        player.setMediaItem(
            MediaItem.Builder()
                .setUri(stream.url)
                .setMediaId(track.key)
                .setMimeType(stream.mimeType)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .setAlbumTitle(track.album.ifEmpty { null })
                        .setArtworkUri(track.artwork?.let(Uri::parse))
                        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
                        .build(),
                )
                .build(),
        )
        player.prepare()
        player.play()
        // Connecting starts the service that keeps the music alive in the background.
        if (controller == null) {
            controller = MediaController.Builder(context, SessionToken(context, ComponentName(context, MusicPlaybackService::class.java))).buildAsync()
        }
    }

    override fun play() = onMain { player.play() }
    override fun pause() = onMain { player.pause() }
    override fun stop() = onMain {
        player.stop()
        player.clearMediaItems()
        controller?.let(MediaController::releaseFuture)
        controller = null
    }

    override fun seekTo(positionMs: Long) = onMain { player.seekTo(positionMs) }

    override val positionMs: Long
        get() { if (Looper.myLooper() == Looper.getMainLooper()) position = player.currentPosition; return position }
    override val durationMs: Long
        get() {
            if (Looper.myLooper() == Looper.getMainLooper()) duration = player.duration.takeIf { it != C.TIME_UNSET } ?: 0L
            return duration
        }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post(block)
    }

    companion object {
        lateinit var appContext: Context
        internal var session: MediaSession? = null
    }
}

/** Gives the session next and previous buttons; the queue itself is kept by [MusicPlayer]. */
@OptIn(UnstableApi::class)
private class QueuePlayer(player: Player, private val listener: MusicEngineListener) : ForwardingPlayer(player) {
    override fun getAvailableCommands(): Player.Commands = super.getAvailableCommands().buildUpon()
        .addAll(COMMAND_SEEK_TO_NEXT, COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, COMMAND_SEEK_TO_PREVIOUS, COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
        .build()

    override fun isCommandAvailable(command: Int): Boolean = availableCommands.contains(command)
    override fun seekToNext() = listener.onNext()
    override fun seekToNextMediaItem() = listener.onNext()
    override fun seekToPrevious() = listener.onPrevious()
    override fun seekToPreviousMediaItem() = listener.onPrevious()
}

class MusicPlaybackService : MediaSessionService() {
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = AndroidMusicEngine.session

    override fun onTaskRemoved(rootIntent: android.content.Intent?) {
        // Swiping the app away stops paused music; music that is playing goes on.
        val player = AndroidMusicEngine.session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }
}

internal actual fun createMusicEngine(listener: MusicEngineListener): MusicEngine =
    AndroidMusicEngine(AndroidMusicEngine.appContext, listener)
