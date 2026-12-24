package tv.oboy.app.features.music

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import kotlinx.cinterop.reinterpret
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerItemFailedToPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerItemStatusFailed
import platform.AVFoundation.AVPlayerTimeControlStatusPlaying
import platform.AVFoundation.AVPlayerTimeControlStatusWaitingToPlayAtSpecifiedRate
import platform.AVFoundation.AVURLAsset
import platform.AVFoundation.currentItem
import platform.AVFoundation.currentTime
import platform.AVFoundation.duration
import platform.AVFoundation.pause
import platform.AVFoundation.play
import platform.AVFoundation.replaceCurrentItemWithPlayerItem
import platform.AVFoundation.seekToTime
import platform.AVFoundation.timeControlStatus
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMakeWithSeconds
import platform.Foundation.NSFileHandle
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSTimer
import platform.Foundation.NSURL
import platform.Foundation.closeFile
import platform.Foundation.fileHandleForReadingAtPath
import platform.Foundation.readDataOfLength
import platform.MediaPlayer.MPChangePlaybackPositionCommandEvent
import platform.MediaPlayer.MPMediaItemPropertyAlbumTitle
import platform.MediaPlayer.MPMediaItemPropertyArtist
import platform.MediaPlayer.MPMediaItemPropertyPlaybackDuration
import platform.MediaPlayer.MPMediaItemPropertyTitle
import platform.MediaPlayer.MPNowPlayingInfoCenter
import platform.MediaPlayer.MPNowPlayingInfoPropertyElapsedPlaybackTime
import platform.MediaPlayer.MPNowPlayingInfoPropertyPlaybackRate
import platform.MediaPlayer.MPRemoteCommandCenter
import platform.MediaPlayer.MPRemoteCommandHandlerStatusSuccess

/** Plays music with AVPlayer, with the lock screen and headset buttons. */
@OptIn(ExperimentalForeignApi::class)
private class IosMusicEngine(private val listener: MusicEngineListener) : MusicEngine {
    private val player = AVPlayer()
    private var track: MusicTrack? = null
    private var commandsReady = false
    private var playing = false
    private var buffering = false
    private var reportedFailure = false
    /** False while a film has the lock screen and headset buttons. */
    private var ownsButtons = false

    init {
        val center = NSNotificationCenter.defaultCenter
        val queue = NSOperationQueue.mainQueue
        center.addObserverForName(AVPlayerItemDidPlayToEndTimeNotification, null, queue) { note ->
            if (note?.`object` == player.currentItem) listener.onEnded()
        }
        center.addObserverForName(AVPlayerItemFailedToPlayToEndTimeNotification, null, queue) { note ->
            if (note?.`object` == player.currentItem) fail()
        }
        NSTimer.scheduledTimerWithTimeInterval(0.4, repeats = true) { _ -> check() }
    }

    private fun check() {
        val item = player.currentItem ?: return
        if (item.status == AVPlayerItemStatusFailed) return fail()
        val nowPlaying = player.timeControlStatus == AVPlayerTimeControlStatusPlaying
        val nowBuffering = player.timeControlStatus == AVPlayerTimeControlStatusWaitingToPlayAtSpecifiedRate
        if (nowBuffering != buffering) { buffering = nowBuffering; listener.onBuffering(nowBuffering) }
        if (nowPlaying != playing) { playing = nowPlaying; listener.onPlaying(nowPlaying); publish() }
    }

    private fun fail() {
        if (reportedFailure) return
        reportedFailure = true
        listener.onError("This song's link couldn't be played")
    }

    override fun load(stream: MusicStream, track: MusicTrack) {
        this.track = track
        ownsButtons = true
        reportedFailure = false
        val url = NSURL.URLWithString(stream.url) ?: return fail()
        AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryPlayback, null)
        AVAudioSession.sharedInstance().setActive(true, null)
        val options: Map<Any?, *>? = when {
            // AVPlayer goes by the file's name, which can be a wrong guess for a downloaded song.
            url.fileURL -> audioMimeType(url)?.let { mapOf("AVURLAssetOverrideMIMETypeKey" to it) }
            stream.headers.isNotEmpty() -> mapOf("AVURLAssetHTTPHeaderFieldsKey" to stream.headers)
            else -> null
        }
        player.replaceCurrentItemWithPlayerItem(AVPlayerItem(asset = AVURLAsset(uRL = url, options = options)))
        buffering = true
        listener.onBuffering(true)
        connectCommands()
        player.play()
        publish()
    }

    override fun play() {
        ownsButtons = true
        setCommandsEnabled(true)
        player.play()
    }

    override fun pause() { player.pause() }

    override fun yieldToVideo() {
        player.pause()
        ownsButtons = false
        setCommandsEnabled(false)
    }

    override fun stop() {
        player.pause()
        player.replaceCurrentItemWithPlayerItem(null)
        track = null
        playing = false
        MPNowPlayingInfoCenter.defaultCenter().nowPlayingInfo = null
        setCommandsEnabled(false)
    }

    override fun seekTo(positionMs: Long) {
        player.seekToTime(CMTimeMakeWithSeconds(positionMs / 1000.0, 1000))
        publish(positionMs / 1000.0)
    }

    override val positionMs: Long get() = seconds(CMTimeGetSeconds(player.currentTime()))
    override val durationMs: Long get() = player.currentItem?.let { seconds(CMTimeGetSeconds(it.duration)) } ?: 0L

    private fun seconds(value: Double): Long = if (value.isNaN() || value.isInfinite()) 0L else (value * 1000).toLong().coerceAtLeast(0)

    private fun publish(positionSec: Double = positionMs / 1000.0) {
        val t = track?.takeIf { ownsButtons } ?: return
        MPNowPlayingInfoCenter.defaultCenter().nowPlayingInfo = mapOf<Any?, Any?>(
            MPMediaItemPropertyTitle to t.title,
            MPMediaItemPropertyArtist to t.artist,
            MPMediaItemPropertyAlbumTitle to t.album,
            MPMediaItemPropertyPlaybackDuration to (durationMs.takeIf { it > 0 } ?: (t.durationSec * 1000L)) / 1000.0,
            MPNowPlayingInfoPropertyElapsedPlaybackTime to positionSec,
            MPNowPlayingInfoPropertyPlaybackRate to if (playing) 1.0 else 0.0,
        )
    }

    private fun setCommandsEnabled(on: Boolean) {
        val c = MPRemoteCommandCenter.sharedCommandCenter()
        listOf(c.nextTrackCommand, c.previousTrackCommand).forEach { it.enabled = on }
    }

    private fun connectCommands() {
        setCommandsEnabled(true)
        if (commandsReady) return
        commandsReady = true
        val c = MPRemoteCommandCenter.sharedCommandCenter()
        // The film player uses the same buttons, so only answer while the music owns them.
        fun handle(action: () -> Unit) = { _: Any? -> if (ownsButtons && track != null) action(); MPRemoteCommandHandlerStatusSuccess }
        c.playCommand.addTargetWithHandler(handle { play() })
        c.pauseCommand.addTargetWithHandler(handle { pause() })
        c.togglePlayPauseCommand.addTargetWithHandler(handle { if (playing) pause() else play() })
        c.nextTrackCommand.addTargetWithHandler(handle { listener.onNext() })
        c.previousTrackCommand.addTargetWithHandler(handle { listener.onPrevious() })
        c.changePlaybackPositionCommand.addTargetWithHandler { event ->
            if (ownsButtons && track != null) (event as? MPChangePlaybackPositionCommandEvent)?.let { seekTo((it.positionTime * 1000).toLong()) }
            MPRemoteCommandHandlerStatusSuccess
        }
    }
}

/** The kind of audio in a downloaded file, from its first bytes; null when they aren't known. */
@OptIn(ExperimentalForeignApi::class)
private fun audioMimeType(url: NSURL): String? {
    val file = NSFileHandle.fileHandleForReadingAtPath(url.path ?: return null) ?: return null
    val head = file.readDataOfLength(12u)
    file.closeFile()
    val bytes = head.bytes?.reinterpret<ByteVar>() ?: return null
    val text = CharArray(head.length.toInt()) { Char(bytes[it].toInt() and 0xFF) }.concatToString()
    return when {
        text.startsWith("fLaC") -> "audio/flac"
        text.startsWith("ID3") -> "audio/mpeg"
        text.startsWith("ftyp", 4) -> "audio/mp4"
        text.startsWith("RIFF") -> "audio/wav"
        text.length > 1 && text[0].code == 0xFF && text[1].code and 0xF6 == 0xF0 -> "audio/aac"
        text.length > 1 && text[0].code == 0xFF && text[1].code and 0xE0 == 0xE0 -> "audio/mpeg"
        else -> null
    }
}

internal actual fun createMusicEngine(listener: MusicEngineListener): MusicEngine = IosMusicEngine(listener)
