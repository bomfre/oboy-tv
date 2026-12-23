package tv.oboy.app.features.sports

import tv.oboy.app.features.iptv.iptvJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class SportsTest {
    @Test
    fun parsesEspnDatesWithoutSeconds() {
        assertEquals(1798056000L, EspnScores.parseDate("2026-12-23T20:00Z"))
        assertNotNull(EspnScores.parseDate("2026-12-23T20:00:00Z"))
    }

    @Test
    fun parsesAScoreboard() {
        val json = """
            {"leagues":[{"name":"Premier League"}],"events":[{"id":"1","date":"2026-12-23T20:00Z","name":"Chelsea at Arsenal",
             "status":{"type":{"state":"in","shortDetail":"35'"}},
             "competitions":[{"competitors":[
               {"homeAway":"home","score":"2","team":{"id":"359","displayName":"Arsenal","shortDisplayName":"Arsenal","abbreviation":"ARS","color":"c8102e"}},
               {"homeAway":"away","score":"1","team":{"id":"363","displayName":"Chelsea","shortDisplayName":"Chelsea"}}],
               "broadcasts":[{"names":["Sky Sports"]}]}]}]}
        """.trimIndent()
        val events = EspnScores.parseScoreboard(iptvJson.parseToJsonElement(json), leagueById("soccer/eng.1")!!)
        val e = events.single()
        assertEquals(MatchState.LIVE, e.state)
        assertEquals("Arsenal", e.home?.name)
        assertEquals("1", e.away?.score)
        assertEquals(listOf("Sky Sports"), e.broadcasts)
        assertEquals(0xFFC8102EL, e.home?.color)
    }
}
