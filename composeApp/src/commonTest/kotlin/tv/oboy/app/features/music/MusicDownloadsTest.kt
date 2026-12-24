package tv.oboy.app.features.music

import kotlinx.serialization.json.jsonObject
import tv.oboy.app.features.downloads.DownloadItem
import tv.oboy.app.features.downloads.DownloadStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MusicDownloadsTest {
    private fun track(id: String, title: String = id, artist: String = "Band") =
        MusicTrack(source = "addon:x", id = id, title = title, artist = artist, streamUrl = "https://x/$id")

    private fun item(track: MusicTrack, status: DownloadStatus) = DownloadItem(
        id = track.id, contentType = "music", parentMetaId = track.key, parentMetaType = "music", videoId = track.key, title = track.title,
        streamTitle = "", providerName = "", sourceUrl = "", fileName = track.id, status = status,
        createdAtEpochMs = 0, updatedAtEpochMs = 0, musicTrack = track,
    )

    private fun stream(url: String, quality: String = "", lossless: Boolean? = null) = MusicStream(url, quality = quality, lossless = lossless)

    @Test
    fun namesFilesAfterTheSongAndItsFormat() {
        assertEquals("AC_DC - Who_ Me__1.flac", musicFileName(track("a", "Who? Me?", "AC/DC"), stream("https://x/a.flac?key=1.mp3"), "1"))
        assertEquals("ሙዚቃ - ዘፈን_1.flac", musicFileName(track("a", "ዘፈን", "ሙዚቃ"), stream("https://x/play/7", lossless = true), "1"))
        assertTrue(musicFileName(track("a"), stream("https://x/play/7", quality = "MP3 320 kbps"), "1").endsWith(".mp3"))
        assertTrue(musicFileName(track("a"), stream("https://x/play/7"), "1").endsWith(".mp3"))
        assertTrue(musicFileName(track("a", "x".repeat(400)), stream("https://x/a.flac"), "1").length < 80)
    }

    @Test
    fun queuesEachSongOnceWithoutItsExpiringLink() {
        val state = MusicDownloadsState().withQueued(listOf(track("a"), track("b"))).withQueued(listOf(track("b"), track("c")))
        assertEquals(listOf("a", "b", "c"), state.queue.map { it.id })
        assertTrue(state.queue.all { it.streamUrl == null })
    }

    @Test
    fun remembersAlbumsButNotThePersonsOwnPlaylists() {
        val album = MusicItem(MusicItemKind.ALBUM, "addon:x", "1", "Album")
        val saved = MusicDownloadsState().withItem(album, listOf(track("a"))).withItem(album, listOf(track("a"), track("b")))
        assertEquals(listOf(2), saved.items.map { it.tracks.size })
        assertTrue(MusicDownloadsState().withItem(album.copy(source = LOCAL_SOURCE), listOf(track("a"))).items.isEmpty())
    }

    @Test
    fun countsWhatIsSavedAndWhatIsLeft() {
        val tracks = listOf(track("a"), track("b"), track("c"), track("d"))
        val downloads = listOf(item(tracks[0], DownloadStatus.Completed), item(tracks[1], DownloadStatus.Downloading), item(tracks[2], DownloadStatus.Failed))
        assertEquals(MusicDownloadProgress(total = 4, done = 1, pending = 2), musicDownloadProgress(tracks, listOf(tracks[3], track("other")), downloads))
        assertTrue(musicDownloadProgress(tracks.take(1), emptyList(), downloads).allDone)
    }

    @Test
    fun readsWhetherAnAddonAllowsDownloads() {
        fun allowed(extra: String) = MusicAddonProtocol.parseManifest(
            "https://x", musicJson.parseToJsonElement("""{"id":"x","name":"X","resources":["search","stream"]$extra}""").jsonObject,
        ).allowsDownloads
        assertTrue(allowed(""))
        listOf("0", "false", "\"0\"", "\"False\"").forEach { assertFalse(allowed(""","allowDownloads":$it"""), it) }
        listOf("1", "true", "\"sometimes\"").forEach { assertTrue(allowed(""","allowDownloads":$it"""), it) }
    }
}
