package tv.oboy.app.features.iptv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IptvTest {
    @Test
    fun parsesM3uAndGuessesKinds() {
        val text = """
            #EXTM3U url-tvg="http://g/epg.xml"
            #EXTINF:-1 tvg-id="bbc1" tvg-logo="http://l/bbc.png" group-title="UK, News",BBC One HD
            http://s/live/1.ts
            #EXTINF:-1 group-title="Movies",The Film (2021)
            http://s/movie/u/p/5.mkv
            #EXTINF:-1 group-title="Shows",Some Show S01E02
            http://s/series/u/p/9.mp4
        """.trimIndent()
        val list = M3uParser.parse(text)
        assertEquals(listOf("http://g/epg.xml"), list.guides)
        assertEquals(3, list.entries.size)
        assertEquals("BBC One HD", list.entries[0].name)
        assertEquals("UK, News", list.entries[0].group)
        assertEquals(M3uKind.LIVE, list.entries[0].kind)
        assertEquals(M3uKind.MOVIE, list.entries[1].kind)
        assertEquals(M3uKind.SERIES, list.entries[2].kind)
        assertEquals(Triple("Some Show", 1, 2), M3uParser.splitEpisode(list.entries[2].name))
    }

    @Test
    fun searchIgnoresSymbolsOrderAndSmallTypos() {
        assertTrue(IptvSearch.score("Spider-Man: No Way Home", "spider man") > 0)
        assertTrue(IptvSearch.score("Spider-Man: No Way Home", "spiderman") > 0)
        assertTrue(IptvSearch.score("Spider-Man: No Way Home", "home spider") > 0)
        assertTrue(IptvSearch.score("Spider-Man: No Way Home", "spidr man") > 0)
        assertTrue(IptvSearch.score("Café Society", "cafe") > 0)
        assertEquals(0, IptvSearch.score("Batman Begins", "superman"))
        val ranked = IptvSearch.rank(listOf("BBC One", "BBC One HD", "CBBC"), "bbc one") { it }
        assertEquals("BBC One", ranked.first())
    }

    @Test
    fun cleansNamesAndGroupsChannelCopies() {
        assertEquals("The Film (2021)", IptvNames.cleanTitle("|EN| The Film (2021) [4K]"))
        assertEquals(IptvNames.channelKey("UK: BBC One FHD"), IptvNames.channelKey("BBC ONE HD"))
    }

    @Test
    fun normalizesMacAddresses() {
        assertEquals("00:1A:79:AB:CD:EF", normalizeMac("00 1a 79 ab cd ef"))
        assertEquals("00:1A:79:AB:CD:EF", normalizeMac("001A79ABCDEF"))
        assertNull(normalizeMac("hello"))
    }

    @Test
    fun findsPortalEndpoints() {
        assertEquals(
            listOf("http://p.tv/portal.php", "http://p.tv/server/load.php", "http://p.tv/stalker_portal/server/load.php"),
            StalkerClient.endpointCandidates("p.tv/c/"),
        )
        assertEquals(listOf("http://p.tv/stalker_portal/server/load.php"), StalkerClient.endpointCandidates("http://p.tv/stalker_portal/c/"))
    }

    @Test
    fun encodesPortalCommands() {
        val cmd = "ffmpeg http://x/y?a=1&b=2"
        assertEquals(cmd, unb64(b64(cmd)))
        assertEquals("http://x/y?a=1&b=2", StalkerClient.cleanCmd(cmd))
    }

    @Test
    fun timeshiftStartFormat() {
        assertEquals("2026-12-22:20-05", LiveGuide.xtreamTimeshiftStart("2026-12-22 20:05:00"))
        assertEquals(null, LiveGuide.xtreamTimeshiftStart("tonight"))
    }
}
