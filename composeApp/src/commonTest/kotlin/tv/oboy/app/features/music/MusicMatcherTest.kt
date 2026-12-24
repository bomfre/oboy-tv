package tv.oboy.app.features.music

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MusicMatcherTest {
    private fun song(title: String, artist: String, seconds: Int = 0, id: String = title, album: String = "", isrc: String? = null) =
        MusicTrack("addon:x", id, title, artist, album, seconds, isrc = isrc)

    private fun matches(wanted: MusicTrack, found: MusicTrack) = MusicMatcher.score(wanted, found) > 0

    @Test
    fun ignoresFeaturedArtistsAccentsAndEditions() {
        assertTrue(matches(song("Déjà Vu (feat. JAY-Z)", "Beyoncé", 240), song("Deja Vu", "Beyonce", 241)))
        assertTrue(matches(song("Here Comes The Sun - Remastered 2009", "The Beatles", 185), song("Here Comes the Sun", "Beatles", 185)))
    }

    @Test
    fun refusesOtherRecordings() {
        val wanted = song("Hello", "Adele", 295)
        assertTrue(!matches(wanted, song("Hello (Live)", "Adele", 296)))
        assertTrue(!matches(wanted, song("Hello - Karaoke Version", "Adele", 295)))
        assertTrue(!matches(wanted, song("Hello", "Lionel Richie", 295)))
        assertTrue(!matches(wanted, song("Hello", "Adele", 180)))
        assertTrue(!matches(wanted, song("Hello Again", "Adele", 295)))
    }

    @Test
    fun keepsVersionWordsThatAreJustPartOfTheTitle() {
        assertTrue(matches(song("Live Forever", "Oasis", 276), song("Live Forever (Remastered)", "Oasis", 276)))
    }

    @Test
    fun handlesTitlesInOtherScripts() {
        assertTrue(matches(song("夜に駆ける", "YOASOBI", 261), song("夜に駆ける", "YOASOBI", 261)))
        assertTrue(!matches(song("夜に駆ける", "YOASOBI", 261), song("群青", "YOASOBI", 261)))
    }

    @Test
    fun picksTheClosestOne() {
        val wanted = song("Yellow", "Coldplay", 266, album = "Parachutes")
        val best = MusicMatcher.best(wanted, listOf(song("Yellow", "Coldplay", 280, id = "far"), song("Yellow", "Coldplay", 267, id = "near", album = "Parachutes")))
        assertEquals("near", best?.id)
        assertNull(MusicMatcher.best(wanted, listOf(song("Clocks", "Coldplay", 266))))
    }

    @Test
    fun theSameRecordingCodeAlwaysMatches() {
        assertTrue(matches(song("A", "B", isrc = "GBAYE0601498"), song("Something else", "C", isrc = "gbaye0601498")))
    }

    @Test
    fun searchesWithTheApostropheAndWithoutExtras() {
        assertEquals("Don't Approach Me", MusicMatcher.searchTitle("Don't Approach Me (feat. Eminem)"))
        assertEquals("Stay With Me", MusicMatcher.searchTitle("Stay With Me - Remastered"))
        assertEquals("(What's the Story)", MusicMatcher.searchTitle("(What's the Story)"))
        assertTrue(matches(song("Don't Approach Me (feat. Eminem)", "Xzibit", 277), song("Dont Approach Me", "Xzibit ft. Eminem", 278)))
        assertTrue(!matches(song("Stay With Me", "Sam Smith"), song("Stay", "Sam Smith")))
    }

    @Test
    fun readsFileLikeTitles() {
        val wanted = song("Live Forever", "Oasis", 276)
        assertTrue(matches(wanted, song("03 - Live Forever", "Oasis", 276)))
        assertTrue(matches(wanted, song("Oasis - Live Forever", "Oasis")))
        assertTrue(matches(wanted, song("03. Oasis - Live Forever", "")))
        assertTrue(!matches(wanted, song("Oasis - Live Forever (Live)", "Oasis")))
        assertTrue(!matches(song("Problems", "Jay-Z"), song("99 Problems", "Jay-Z")))
    }
}
