package tv.oboy.app.features.music

import tv.oboy.app.core.sync.joinAppState
import tv.oboy.app.core.ui.movedInOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MusicLibraryTest {
    private fun addon(name: String, enabled: Boolean = true) = MusicAddon(url = "https://$name.example", id = name, name = name, enabled = enabled)
    private fun track(source: String) = MusicTrack(source, "1", "Song", "Artist")
    private fun order(track: MusicTrack, addons: List<MusicAddon>, strict: Boolean = true) = musicAddonOrder(track, addons, strict).map { it.name }
    private val album = MusicItem(MusicItemKind.ALBUM, CATALOGUE_SOURCE, "7", "Album")
    private val playlist = MusicItem(MusicItemKind.PLAYLIST, CATALOGUE_SOURCE, "7", "Playlist")

    @Test
    fun `addons are asked in the chosen order without the ones switched off`() {
        assertEquals(listOf("a", "c"), order(track(CATALOGUE_SOURCE), listOf(addon("a"), addon("b", enabled = false), addon("c"))))
    }

    @Test
    fun `the order also holds for a song found in a later addon`() {
        val addons = listOf(addon("a"), addon("b"))
        assertEquals(listOf("a", "b"), order(track(addons[1].source), addons))
        assertEquals(listOf("b", "a"), order(track(addons[1].source), addons, strict = false))
    }

    @Test
    fun `a switched off addon is the last resort for its own songs`() {
        val addons = listOf(addon("a", enabled = false), addon("b"))
        assertEquals(listOf("b", "a"), order(track(addons[0].source), addons))
        assertEquals(listOf("b", "a"), order(track(addons[0].source), addons, strict = false))
    }

    @Test
    fun `albums and playlists are saved and taken out again`() {
        val saved = MusicLibraryState().withSavedToggled(album).withSavedToggled(playlist)
        assertTrue(saved.isSaved(album) && saved.isSaved(playlist))
        val without = saved.withSavedToggled(album)
        assertFalse(without.isSaved(album))
        assertTrue(without.isSaved(playlist))
    }

    @Test
    fun `a library saved before albums existed still loads`() {
        val old = """{"liked":[{"source":"a","id":"1","title":"Song","artist":"Artist"}],"playlists":[],"recent":[]}"""
        val state = musicJson.decodeFromString(MusicLibraryState.serializer(), old)
        assertEquals("a:1", state.liked.single().key)
        assertTrue(state.albums.isEmpty())
        assertTrue(musicJson.decodeFromString(MusicSettings.serializer(), """{"quality":"HIGH"}""").strictAddonOrder)
    }

    @Test
    fun `two devices' libraries join without losing an album or a playlist with the same id`() {
        fun json(state: MusicLibraryState) = musicJson.encodeToString(MusicLibraryState.serializer(), state)
        val joined = joinAppState("music.library", json(MusicLibraryState().withSavedToggled(album)), json(MusicLibraryState().withSavedToggled(playlist).withSavedToggled(album)))
        val state = musicJson.decodeFromString(MusicLibraryState.serializer(), joined!!)
        assertEquals(listOf(album), state.albums)
        assertEquals(listOf(playlist), state.savedPlaylists)
    }

    @Test
    fun `search sources follow the chosen order and leave out the ones switched off`() {
        val addons = listOf(addon("a"), addon("b"))
        val start = musicSearchSources(addons, MusicSettings())
        assertEquals(listOf(CATALOGUE_SOURCE, addons[0].source, addons[1].source), start.map { it.key })
        val settings = MusicSettings(searchOrder = movedInOrder(start.map { it.key }, addons[1].source, -1)).withSearchSource(CATALOGUE_SOURCE, false)
        val sources = musicSearchSources(addons + addon("new"), settings)
        assertEquals(listOf("Deezer catalogue", "b", "a", "new"), sources.map { it.name })
        assertEquals(listOf("b", "a", "new"), sources.filter { it.included }.map { it.name })
    }
}
