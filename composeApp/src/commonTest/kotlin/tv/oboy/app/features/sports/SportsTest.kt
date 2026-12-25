package tv.oboy.app.features.sports

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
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

    private fun game(start: String) = SportEvent(
        id = "1", league = leagueById("soccer/eng.1")!!, leagueName = "Premier League",
        startSec = EspnScores.parseDate(start)!!, state = MatchState.PRE, name = "Sunderland at Manchester United",
        home = Side("360", "Manchester United", "Man Utd"), away = Side("366", "Sunderland", "Sunderland"),
    )

    @Test
    fun yourTeamsCardNamesTheNextGame() {
        val today = LocalDate(2026, 12, 25)
        fun line(e: SportEvent?, loading: Boolean = false) = yourTeamsSummary(e, loading, today, TimeZone.UTC)
        assertEquals("Next: Man Utd vs Sunderland, today 19:05", line(game("2026-12-25T19:05Z")))
        assertEquals("Next: Man Utd vs Sunderland, tomorrow 15:30", line(game("2026-12-26T15:30Z")))
        assertEquals("Next: Man Utd vs Sunderland, Wed 22:30", line(game("2026-12-30T22:30Z")))
        assertEquals("Next: Man Utd vs Sunderland, Sat 2", line(game("2027-01-02T15:00Z")).removeSuffix(" 15:00"))
        assertEquals("Loading your teams' games…", line(null, loading = true))
        assertEquals("No more games coming up", line(null))
    }
}
