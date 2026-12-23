package tv.oboy.app.features.sports

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import tv.oboy.app.features.iptv.IptvHttp
import tv.oboy.app.features.iptv.get
import tv.oboy.app.features.iptv.iptvJson
import tv.oboy.app.features.iptv.objects
import tv.oboy.app.features.iptv.str
import kotlin.time.Instant

/**
 * Scores, fixtures and match details from ESPN's public site API. It needs no key; it is
 * unofficial, so every field is read defensively. The address is here so it is easy to change.
 */
internal object EspnScores {
    var base = "https://site.api.espn.com/apis/site/v2/sports"

    private suspend fun get(url: String): JsonElement = iptvJson.parseToJsonElement(IptvHttp.getText(url, attempts = 2))

    /** [from] and [to] are yyyyMMdd. */
    suspend fun scoreboard(league: League, from: String, to: String = from): List<SportEvent> {
        val range = if (from == to) from else "$from-$to"
        return parseScoreboard(get("$base/${league.id}/scoreboard?dates=$range&limit=200"), league)
    }

    /** A team's played games ([fixtures] false) or coming games ([fixtures] true) in [league]. */
    suspend fun teamSchedule(league: League, teamId: String, fixtures: Boolean): List<SportEvent> =
        parseScoreboard(get("$base/${league.id}/teams/$teamId/schedule" + if (fixtures) "?fixture=true" else ""), league)

    suspend fun summary(league: League, eventId: String): MatchDetail =
        parseSummary(get("$base/${league.id}/summary?event=$eventId"))

    suspend fun teams(league: League): List<TeamInfo> {
        val j = get("$base/${league.id}/teams?limit=500")
        val out = mutableListOf<TeamInfo>()
        for (s in j["sports"].objects()) for (l in s["leagues"].objects()) for (t in l["teams"].objects()) {
            val team = t["team"] as? JsonObject ?: continue
            val id = team["id"].str() ?: continue
            out += TeamInfo(id, team["displayName"].str() ?: continue, logo(team), league.id)
        }
        return out.sortedBy { it.name }
    }

    private fun logo(team: JsonElement?): String? =
        team["logo"].str() ?: team["logos"].objects().firstOrNull()?.get("href").str()

    private fun colour(hex: String?): Long? {
        val h = hex?.removePrefix("#")?.trim() ?: return null
        if (h.length != 6) return null
        return h.toLongOrNull(16)?.let { 0xFF000000 or it }
    }

    internal fun parseScoreboard(j: JsonElement, league: League): List<SportEvent> {
        val leagueName = j["leagues"].objects().firstOrNull()?.get("name").str() ?: league.name
        val out = mutableListOf<SportEvent>()
        for (e in j["events"].objects()) {
            val comp = e["competitions"].objects().firstOrNull()
            val status = e["status"] ?: comp["status"]
            val type = status["type"]
            val start = e["date"].str()?.let { parseDate(it) } ?: continue
            var home: Side? = null
            var away: Side? = null
            val competitors = comp["competitors"].objects()
            if (competitors.size == 2) {
                fun side(c: JsonObject): Side {
                    val t = c["team"] ?: c["athlete"]
                    val name = t["displayName"].str() ?: t["fullName"].str() ?: "?"
                    val score = c["score"].let { (it as? JsonObject)?.get("displayValue").str() ?: it.str() }
                    return Side(
                        id = t["id"].str() ?: c["id"].str() ?: name,
                        name = name,
                        short = t["shortDisplayName"].str() ?: t["shortName"].str() ?: name,
                        abbr = t["abbreviation"].str(),
                        logo = logo(t) ?: t["flag"]["href"].str(),
                        score = score,
                        winner = c["winner"].str() == "true",
                        color = colour(t["color"].str()),
                    )
                }
                val h = competitors.firstOrNull { it["homeAway"].str() == "home" } ?: competitors[0]
                val a = competitors.firstOrNull { it !== h } ?: competitors[1]
                home = side(h); away = side(a)
            }
            val names = linkedSetOf<String>()
            for (b in comp["broadcasts"].objects()) {
                (b["names"] as? kotlinx.serialization.json.JsonArray)?.forEach { n -> n.str()?.let(names::add) }
            }
            for (b in comp["geoBroadcasts"].objects()) b["media"]["shortName"].str()?.let(names::add)
            out += SportEvent(
                id = e["id"].str() ?: "",
                league = league,
                leagueName = leagueName,
                startSec = start,
                state = when (type["state"].str()) { "in" -> MatchState.LIVE; "post" -> MatchState.POST; else -> MatchState.PRE },
                name = e["name"].str() ?: e["shortName"].str() ?: "",
                detail = type["shortDetail"].str() ?: type["detail"].str(),
                home = home,
                away = away,
                broadcasts = names.toList(),
                venue = comp["venue"]["fullName"].str() ?: e["venue"]["displayName"].str(),
            )
        }
        return out
    }

    /** ESPN dates look like 2026-12-22T20:00Z (no seconds). */
    internal fun parseDate(raw: String): Long? {
        val fixed = if (Regex("T\\d{2}:\\d{2}Z$").containsMatchIn(raw)) raw.dropLast(1) + ":00Z" else raw
        return runCatching { Instant.parse(fixed).epochSeconds }.getOrNull()
    }

    internal fun parseSummary(j: JsonElement): MatchDetail {
        val moments = mutableListOf<MatchMoment>()
        for (k in j["keyEvents"].objects() + j["scoringPlays"].objects()) {
            val type = k["type"]["text"].str() ?: ""
            val text = k["text"].str() ?: k["shortText"].str() ?: type
            if (text.isEmpty()) continue
            moments += MatchMoment(
                clock = k["clock"]["displayValue"].str() ?: k["period"]["number"].str() ?: "",
                text = text,
                team = k["team"]["displayName"].str(),
                scoring = k["scoringPlay"].str() == "true" || type.lowercase().contains("goal"),
            )
        }
        val stats = mutableListOf<StatLine>()
        val teams = j["boxscore"]["teams"].objects()
        if (teams.size == 2) {
            val h = teams.firstOrNull { it["homeAway"].str() == "home" } ?: teams[0]
            val a = teams.firstOrNull { it !== h } ?: teams[1]
            val away = a["statistics"].objects().associateBy { it["name"].str() }
            for (s in h["statistics"].objects()) {
                val name = s["name"].str()
                val other = away[name] ?: continue
                stats += StatLine(s["label"].str() ?: name ?: "", s["displayValue"].str() ?: "", other["displayValue"].str() ?: "")
            }
        }
        val venue = j["gameInfo"]["venue"]
        return MatchDetail(
            moments = moments,
            stats = stats,
            venue = venue["fullName"].str(),
            city = listOfNotNull(venue["address"]["city"].str(), venue["address"]["country"].str()).joinToString(", ").ifEmpty { null },
        )
    }
}
