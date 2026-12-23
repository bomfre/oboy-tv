package tv.oboy.app.features.player

/** External players on a computer read subtitle links directly. */
actual object SubtitleCacheProvider {
    actual suspend fun cacheForExternalPlayer(subtitles: List<SubtitleInput>): List<SubtitleInput>? = subtitles
}
