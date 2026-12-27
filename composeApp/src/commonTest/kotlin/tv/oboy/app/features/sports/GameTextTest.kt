package tv.oboy.app.features.sports

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GameTextTest {
    private fun game(home: Side?, away: Side?, league: String = "soccer/eng.1") = SportEvent(
        id = "1", league = leagueById(league)!!, leagueName = "L", startSec = 0, state = MatchState.LIVE, name = "Game",
        home = home, away = away,
    )
    private val united = Side("1", "Manchester United", "Man United", "MAN")
    private val spurs = Side("2", "Tottenham Hotspur", "Tottenham", "TOT")
    private val game = game(united, spurs)

    @Test
    fun knowsAGameByItsTwoTeams() {
        assertTrue(GameText.isAbout(game, "Live: Man Utd v Tottenham"))
        assertTrue(GameText.isAbout(game, "Manchester United - Spurs"))
        assertTrue(GameText.isAbout(game, "MAN vs TOT"))
        assertFalse(GameText.isAbout(game, "Man City v Tottenham"))
        assertFalse(GameText.isAbout(game, "Match of the day"))
    }

    @Test
    fun oneTeamNeedsMoreThanItsName() {
        assertTrue(GameText.isAbout(game, "Premier League: Tottenham at home"))
        assertFalse(GameText.isAbout(game, "The story of Manchester United"))
    }

    @Test
    fun recordingsAreNotLive() {
        assertFalse(GameText.isAbout(game, "Man Utd v Tottenham Highlights"))
        assertFalse(GameText.isAbout(game, "Premier League Classics: Man Utd v Spurs"))
    }

    @Test
    fun racesGoByCompetition() {
        val race = game(null, null, "racing/f1")
        assertTrue(GameText.isAbout(race, "Live Formula 1: Race"))
        assertFalse(GameText.isAbout(race, "Tennis"))
    }
}
