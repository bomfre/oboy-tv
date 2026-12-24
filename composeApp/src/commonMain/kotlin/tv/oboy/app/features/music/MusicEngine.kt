package tv.oboy.app.features.music

/** What the platform's audio player tells [MusicPlayer]. Calls may come from any thread. */
internal interface MusicEngineListener {
    fun onPlaying(playing: Boolean)
    fun onBuffering(buffering: Boolean)
    fun onEnded()
    fun onError(message: String)
    /** The next and previous buttons on the lock screen, notification, headset or media keys. */
    fun onNext()
    fun onPrevious()
}

/** Plays one song at a time and keeps playing when the app is in the background. */
internal interface MusicEngine {
    fun load(stream: MusicStream, track: MusicTrack)
    fun play()
    fun pause()
    fun stop()
    /** A film or channel starts: be quiet and leave the media buttons to it. */
    fun yieldToVideo() = pause()
    fun seekTo(positionMs: Long)
    val positionMs: Long
    val durationMs: Long
}

internal expect fun createMusicEngine(listener: MusicEngineListener): MusicEngine
