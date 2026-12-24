package tv.oboy.app.features.music

import tv.oboy.app.features.iptv.IptvSearch
import kotlin.math.abs

/** Decides whether a song found on an addon is the song that was asked for. */
internal object MusicMatcher {
    /** Words that make a different recording. Both sides must agree on them. */
    private val versionWords = setOf(
        "live", "remix", "karaoke", "instrumental", "acoustic", "cover", "sped", "slowed", "nightcore", "8d", "demo", "acapella", "unplugged",
    )
    private val featuring = Regex("""\b(feat|ft|featuring)\b.*""", RegexOption.IGNORE_CASE)
    private val brackets = Regex("""[(\[]([^)\]]*)[)\]]""")
    private val edition = Regex("""\b(\d{4}\s+)?(remaster(ed)?|mono|stereo|deluxe|bonus track|single version|album version|explicit|clean|original mix)\b.*""")

    fun baseTitle(title: String): String {
        val lower = title.lowercase()
        val withoutBrackets = brackets.replace(lower, " ")
        val main = withoutBrackets.substringBefore(" - ")
        val cleaned = featuring.replace(main, " ")
        return IptvSearch.fold(cleaned).ifEmpty { IptvSearch.fold(lower) }
    }

    /** The title to search for: without extras, but with its apostrophes, which many searches need. */
    fun searchTitle(title: String): String {
        val main = featuring.replace(brackets.replace(title, " ").substringBefore(" - "), " ")
        return main.split(' ').filter { it.isNotBlank() }.joinToString(" ").ifEmpty { title.trim() }
    }

    private val trackNumber = Regex("""^\s*(\d{1,3}\s*[.)_-]|0\d)\s*""")

    /** The ways a file-like title can be read: as it is, without its track number, and without "Artist - ". */
    private fun readings(title: String, artist: Set<String>): List<String> {
        val plain = trackNumber.replace(title, "")
        val before = artistWords(plain.substringBefore(" - ", ""))
        val named = plain.substringAfter(" - ").takeIf { before.isNotEmpty() && artist.isNotEmpty() && artist.containsAll(before) }
        return listOfNotNull(title, plain, named).filter { it.isNotBlank() }.distinct()
    }

    private fun versions(title: String): Set<String> {
        val lower = title.lowercase()
        // "Live" and "cover" are ordinary words inside a title; they name a version only in its extra part.
        val extra = brackets.findAll(lower).joinToString(" ") { it.groupValues[1] } + " " + lower.substringAfter(" - ", "")
        return IptvSearch.words(edition.replace(extra, " ")).filter { it in versionWords }.toSet()
    }

    private fun artistWords(artist: String): Set<String> =
        IptvSearch.words(artist).filter { it !in setOf("the", "and", "feat", "ft", "featuring", "with", "x") }.toSet()

    /** 0 means a different song; higher is a better match. */
    fun score(wanted: MusicTrack, found: MusicTrack): Int {
        if (wanted.isrc != null && wanted.isrc.equals(found.isrc, ignoreCase = true)) return 1000
        val title = baseTitle(wanted.title).replace(" ", "")
        val wantedVersions = versions(wanted.title)
        val wantedArtist = artistWords(wanted.artist)
        val same = readings(found.title, wantedArtist).any { baseTitle(it).replace(" ", "") == title && versions(it) == wantedVersions }
        if (!same) return 0
        var score = 100
        // Some addons put the artist in the title only.
        val foundArtist = artistWords(found.artist).ifEmpty { artistWords(found.title) }
        if (wantedArtist.isNotEmpty()) {
            val shared = wantedArtist.count { it in foundArtist }
            if (shared == 0) return 0
            score += 60 * shared / wantedArtist.size
        }
        if (wanted.durationSec > 0 && found.durationSec > 0) {
            val gap = abs(wanted.durationSec - found.durationSec)
            if (gap > 20) return 0
            score += 40 - gap * 2
        }
        if (wanted.album.isNotEmpty() && IptvSearch.fold(wanted.album) == IptvSearch.fold(found.album)) score += 20
        return score
    }

    fun best(wanted: MusicTrack, found: List<MusicTrack>): MusicTrack? =
        found.map { it to score(wanted, it) }.filter { it.second > 0 }.maxByOrNull { it.second }?.first
}
