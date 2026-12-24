package tv.oboy.app.features.sports

import kotlinx.serialization.Serializable

enum class Sport(val label: String) {
    FOOTBALL("Football"),
    BASKETBALL("Basketball"),
    AMERICAN_FOOTBALL("American football"),
    BASEBALL("Baseball"),
    HOCKEY("Hockey"),
    MOTORSPORT("Motorsport"),
    FIGHTING("MMA"),
}

/** A competition the score service can load. [id] is the service path, e.g. "soccer/eng.1". */
data class League(
    val id: String,
    val name: String,
    val sport: Sport,
    val defaultOn: Boolean = false,
    /** Words that name this competition's programmes in a TV guide or a channel name. */
    val keywords: List<String> = emptyList(),
)

val Leagues: List<League> = listOf(
    League("soccer/eng.1", "Premier League", Sport.FOOTBALL, true, listOf("premier league", "epl")),
    League("soccer/esp.1", "LaLiga", Sport.FOOTBALL, true, listOf("laliga", "la liga")),
    League("soccer/ita.1", "Serie A", Sport.FOOTBALL, true, listOf("serie a")),
    League("soccer/ger.1", "Bundesliga", Sport.FOOTBALL, true, listOf("bundesliga")),
    League("soccer/fra.1", "Ligue 1", Sport.FOOTBALL, true, listOf("ligue 1")),
    League("soccer/uefa.champions", "Champions League", Sport.FOOTBALL, true, listOf("champions league", "ucl")),
    League("soccer/uefa.europa", "Europa League", Sport.FOOTBALL, true, listOf("europa league", "uel")),
    League("soccer/uefa.europa.conf", "Conference League", Sport.FOOTBALL, keywords = listOf("conference league")),
    League("soccer/eng.2", "Championship", Sport.FOOTBALL, keywords = listOf("championship", "efl")),
    League("soccer/eng.fa", "FA Cup", Sport.FOOTBALL, keywords = listOf("fa cup")),
    League("soccer/eng.league_cup", "EFL Cup", Sport.FOOTBALL, keywords = listOf("carabao", "league cup")),
    League("soccer/ned.1", "Eredivisie", Sport.FOOTBALL, keywords = listOf("eredivisie")),
    League("soccer/por.1", "Primeira Liga", Sport.FOOTBALL, keywords = listOf("primeira liga", "liga portugal")),
    League("soccer/sco.1", "Scottish Premiership", Sport.FOOTBALL, keywords = listOf("scottish premiership", "spfl")),
    League("soccer/tur.1", "Süper Lig", Sport.FOOTBALL, keywords = listOf("super lig")),
    League("soccer/ksa.1", "Saudi Pro League", Sport.FOOTBALL, keywords = listOf("saudi pro league", "roshn")),
    League("soccer/usa.1", "MLS", Sport.FOOTBALL, keywords = listOf("mls")),
    League("soccer/fifa.world", "World Cup", Sport.FOOTBALL, true, listOf("world cup")),
    League("soccer/uefa.nations", "Nations League", Sport.FOOTBALL, keywords = listOf("nations league")),
    League("soccer/caf.nations", "Africa Cup of Nations", Sport.FOOTBALL, keywords = listOf("africa cup", "afcon")),
    League("basketball/nba", "NBA", Sport.BASKETBALL, true, listOf("nba")),
    League("basketball/wnba", "WNBA", Sport.BASKETBALL, keywords = listOf("wnba")),
    League("basketball/mens-college-basketball", "NCAA Men's Basketball", Sport.BASKETBALL, keywords = listOf("college basketball", "ncaa")),
    League("football/nfl", "NFL", Sport.AMERICAN_FOOTBALL, true, listOf("nfl")),
    League("football/college-football", "College Football", Sport.AMERICAN_FOOTBALL, keywords = listOf("college football", "ncaaf")),
    League("baseball/mlb", "MLB", Sport.BASEBALL, keywords = listOf("mlb")),
    League("hockey/nhl", "NHL", Sport.HOCKEY, keywords = listOf("nhl")),
    League("racing/f1", "Formula 1", Sport.MOTORSPORT, true, listOf("formula 1", "f1", "grand prix")),
    League("mma/ufc", "UFC", Sport.FIGHTING, true, listOf("ufc")),
)

fun leagueById(id: String): League? = Leagues.firstOrNull { it.id == id }

enum class MatchState { PRE, LIVE, POST }

data class Side(
    val id: String,
    val name: String,
    val short: String,
    val abbr: String? = null,
    val logo: String? = null,
    val score: String? = null,
    val winner: Boolean = false,
    /** Team colour as 0xAARRGGBB, when the service gives one. */
    val color: Long? = null,
)

data class SportEvent(
    val id: String,
    val league: League,
    val leagueName: String,
    /** Kick-off, epoch seconds. */
    val startSec: Long,
    val state: MatchState,
    /** Event name, used when there are no two sides (races, fight cards). */
    val name: String,
    /** Status text: "35'", "HT", "FT", "Final", "Q3 4:12". */
    val detail: String? = null,
    val home: Side? = null,
    val away: Side? = null,
    val broadcasts: List<String> = emptyList(),
    val venue: String? = null,
) {
    val headToHead: Boolean get() = home != null && away != null
    val key: String get() = "${league.id}#$id"
    fun involves(teamId: String) = home?.id == teamId || away?.id == teamId
}

data class MatchMoment(val clock: String, val text: String, val team: String?, val scoring: Boolean)
data class StatLine(val label: String, val home: String, val away: String)
data class MatchDetail(
    val moments: List<MatchMoment> = emptyList(),
    val stats: List<StatLine> = emptyList(),
    val venue: String? = null,
    val city: String? = null,
)

@Serializable
data class TeamInfo(val id: String, val name: String, val logo: String? = null, val league: String)

@Serializable
data class SportsSettings(
    /** Enabled competitions (League.id); null means the default set. */
    val leagues: Set<String>? = null,
    val teams: List<TeamInfo> = emptyList(),
    /** Spoiler mode: scores stay hidden. */
    val hideScores: Boolean = false,
    /** A pop-up (and a phone notification) this many minutes before a followed team's game. */
    val alertBeforeGames: Boolean = true,
    val alertMinutes: Int = 15,
    /** A pop-up when a followed team scores. */
    val scorePopups: Boolean = true,
    /** Live scores of followed games stay on screen over the player. */
    val scoresOverPlayer: Boolean = true,
    /** Sports channels: null finds them by category name; otherwise only these channel keys count. */
    val sportsChannelKeys: List<String>? = null,
    /** Event cards: "big" (both teams in their colours with crests) or "classic" (the smaller card). */
    val cardStyle: String = "big",
    /** How strongly big cards are painted in the teams' colours: "off", "subtle" or "full". */
    val teamColours: String = "subtle",
) {
    val bigCards: Boolean get() = cardStyle != "classic"
    val enabledLeagues: Set<String> get() = leagues ?: Leagues.filter { it.defaultOn }.map { it.id }.toSet()
    fun follows(league: String, teamId: String) = teams.any { it.league == league && it.id == teamId }
    fun followsEvent(e: SportEvent) = teams.any { it.league == e.league.id && e.involves(it.id) }
}

/** Sports first (followed teams and today's games at the top of Home) or Regular (films and series first). */
enum class HomeStyle(val label: String, val description: String) {
    SPORTS("Sports", "Your teams, today's games and live scores first"),
    REGULAR("Regular", "Continue watching, films and series first; sports further down"),
}
