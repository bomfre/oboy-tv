package tv.oboy.app.features.iptv

import kotlinx.coroutines.test.runTest
import tv.oboy.app.features.addons.AddonManifestParser
import tv.oboy.app.features.addons.ManagedAddon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AddonLiveTvTest {
    private val url = "https://live.example/manifest.json"

    private fun addon(catalogs: String, extra: String = "") = ManagedAddon(
        manifestUrl = url,
        manifest = AddonManifestParser.parse(
            url,
            """{"id":"t","name":"Live addon","version":"1","resources":["catalog","stream"],"types":["tv"],"catalogs":[$catalogs]$extra}""",
        ),
    )

    private fun metas(vararg names: String, genre: String? = null) = names.joinToString(",", """{"metas":[""", "]}") {
        """{"id":"ch:$it","type":"tv","name":"$it"${genre?.let { g -> ""","genres":["$g"]""" }.orEmpty()}}"""
    }

    @Test
    fun picksOnlyLiveCatalogs() {
        val a = addon(
            """{"type":"movie","id":"top","name":"Top films"},
               {"type":"tv","id":"uk","name":"UK channels"},
               {"type":"tv","id":"find","name":"Search","extra":[{"name":"search","isRequired":true}]},
               {"type":"events","id":"today","name":"Today"},
               {"type":"other","id":"x","name":"Live Sports"}""",
        )
        assertEquals(listOf("uk", "today", "x"), AddonLiveTv.liveCatalogs(a.manifest!!).map { it.id })
        val youTube = addon("""{"type":"channel","id":"top","name":"Top"}""", ""","idPrefixes":["yt_id:"]""")
        assertTrue(AddonLiveTv.liveCatalogs(youTube.manifest!!).isEmpty())
    }

    @Test
    fun keepsTheAddonsCategoriesInOrder() = runTest {
        val a = addon("""{"type":"tv","id":"all","name":"Channels","extra":[{"name":"genre","options":["All","Sports","News"]},{"name":"skip"}]}""")
        val list = AddonLiveTv.channels(a) { u ->
            when {
                "genre=Sports" in u -> if ("skip" in u) """{"metas":[]}""" else metas("Sky Sports 1", "Eurosport")
                "genre=News" in u -> if ("skip" in u) """{"metas":[]}""" else metas("BBC News")
                "skip" in u -> """{"metas":[]}"""
                else -> metas("BBC News", "Sky Sports 1", "Eurosport", "Dave")
            }
        }
        assertEquals(
            listOf("Sky Sports 1" to "Sports", "Eurosport" to "Sports", "BBC News" to "News", "Dave" to "Channels"),
            list.map { it.name to it.group },
        )
        assertEquals("tv|ch:Dave", list.last().ref)
        assertEquals("addon:$url", list.last().connectionId)
    }

    @Test
    fun readsEveryPageAndStopsOnRepeats() = runTest {
        val a = addon("""{"type":"tv","id":"all","name":"Channels","extra":[{"name":"skip"}]}""")
        val asked = mutableListOf<String>()
        val list = AddonLiveTv.channels(a) { u ->
            asked += u
            if ("skip=2" in u) metas("C") else metas("A", "B")
        }
        assertEquals(listOf("A", "B", "C"), list.map { it.name })
        assertEquals(3, asked.size)
    }

    @Test
    fun leavesShowsOutAndReportsAnAddonThatFails() = runTest {
        val shows = """{"metas":[{"id":"tt0944947","type":"tv","name":"A show"},{"id":"x1","name":"A channel","description":"Now: news"}]}"""
        val item = AddonLiveTv.parseItems(shows, "tv").second.single()
        assertEquals("x1", item.id)
        assertEquals("tv", item.type)
        assertEquals("Now: news", item.about)
        assertFailsWith<IllegalStateException> {
            AddonLiveTv.channels(addon("""{"type":"tv","id":"a","name":"A"}""")) { error("down") }
        }
    }

    @Test
    fun filesSportsCategoriesUnderSports() {
        val events = addon("""{"type":"events","id":"today","name":"Today"}""").manifest!!.catalogs.single()
        assertEquals("Football", AddonLiveTv.groupName(events, "Football"))
        assertEquals("Sports · Premier picks", AddonLiveTv.groupName(events, "Premier picks"))
        assertEquals(LiveGenre.SPORTS, LiveGenre.of(AddonLiveTv.groupName(events, "Premier picks")))
        val tv = addon("""{"type":"tv","id":"uk","name":"UK"}""").manifest!!.catalogs.single()
        assertEquals("News", AddonLiveTv.groupName(tv, "News"))
    }

    @Test
    fun liveSportsPutsFoundGamesFirstByCompetition() {
        fun ch(name: String, group: String) = LiveChannel(
            id = name, connectionId = "c", sourceName = "s", name = name, logo = null, group = group, number = null,
            key = IptvNames.channelKey(name), ref = name,
        )
        val list = listOf(
            ch("Arsenal vs Chelsea", "Sports"), ch("Film", "Movies"), ch("Quiet", "Sports"),
            ch("ESPN", "Sports"), ch("Sky One", "General"),
        )
        val shown = liveSports(
            list,
            mapOf("espn" to GameOnChannel("Lakers vs Bulls", "NBA"), "skyone" to GameOnChannel("Milan vs Roma", "Serie A")),
        ) { it == "Sports" }
        assertEquals(listOf("ESPN" to "NBA", "Sky One" to "Serie A", "Arsenal vs Chelsea" to "Sports"), shown.map { it.name to it.group })
    }
}
