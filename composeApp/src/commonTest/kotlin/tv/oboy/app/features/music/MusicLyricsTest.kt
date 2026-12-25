package tv.oboy.app.features.music

import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MusicLyricsTest {
    private val song = MusicTrack("a", "1", "Northern Light", "The Lanterns", durationSec = 200)

    private fun json(text: String) = musicJson.parseToJsonElement(text) as JsonObject

    @Test
    fun readsLrcLinesTheirEndsAndRepeats() {
        val lines = LyricsFormats.lrc("[ar:Someone]\n[00:10.50]First line\n[00:14]\n[00:20.5][01:00.123] Chorus \nno time")
        assertEquals(listOf("First line", "Chorus", "Chorus"), lines.map { it.text })
        assertEquals(listOf(10_500L, 20_500L, 60_123L), lines.map { it.startMs })
        assertEquals(14_000L, lines[0].endMs)
    }

    @Test
    fun lrcOffsetMovesLinesEarlier() {
        assertEquals(9_500L, LyricsFormats.lrc("[offset:+500]\n[00:10.00]Hi").single().startMs)
    }

    @Test
    fun readsWordTimesInLrc() {
        val line = LyricsFormats.lrc("[00:12.00] <00:12.00> Slow <00:12.50> morn<00:12.80>ing <00:13.40>").single()
        assertEquals("Slow morning", line.text)
        assertEquals(listOf("Slow ", "morn", "ing"), line.words.map { it.text })
        assertEquals(listOf(12_500L, 12_800L, 13_400L), line.words.map { it.endMs })
    }

    @Test
    fun readsLyricsfile() {
        // One list is indented and the other isn't; both are ordinary YAML.
        val lyrics = LyricsFormats.lyricsfile(
            """
            version: '1.0'
            metadata:
              title: 'It''s: a # title'
              offset_ms: 100
              instrumental: false
            lines:
            - text: "Don't \"wait\" caf\u00e9"
              start_ms: 1000
              end_ms: 3000
              words:
                - text: "Don't "
                  start_ms: 1000
                  end_ms: 1500
                - text: '"wait" '
                  start_ms: 1500
                - text: "caf\u00e9"
                  start_ms: 2000
            - text: Plain words here
              start_ms: 4000
            plain: |
              [Verse 1]
              Don't wait

              Again
            """.trimIndent(),
        )
        assertEquals(listOf("Don't \"wait\" café", "Plain words here"), lyrics.lines.map { it.text })
        assertEquals(listOf(1100L, 1600L, 2100L), lyrics.lines[0].words.map { it.startMs })
        assertEquals(1600L, lyrics.lines[0].words[0].endMs)
        assertTrue(lyrics.hasWords)
        assertEquals("[Verse 1]\nDon't wait\n\nAgain", lyrics.plain)
    }

    @Test
    fun lyricsfileWithoutLines() {
        val lyrics = LyricsFormats.lyricsfile("version: '1.0'\nmetadata:\n  title: x\n  instrumental: true\nlines: []\nplain: ''\n")
        assertTrue(lyrics.instrumental)
        assertTrue(lyrics.lines.isEmpty())
        assertFailsWith<Exception> { SmallYaml.parse("a: &x 1\nb: *x") }
    }

    @Test
    fun readsTtmlWordsSyllablesAndLeavesOutTranslations() {
        val lines = LyricsFormats.ttml(
            """<tt xmlns:ttm="x"><body><div><p begin="0:01.000" end="3.5s" ttm:agent="v1"><span begin="1.0" end="1.4">Rock</span> <span begin="1.5" end="1.8">to</span><span begin="1.8" end="2.2">night</span><span ttm:role="x-bg"><span begin="2.5" end="3">(oh &amp; oh)</span></span><span ttm:role="x-translation">Nope</span></p><p begin="00:00:04.000" end="5">Just<br/>a line</p></div></body></tt>""",
        )
        assertEquals("Rock tonight(oh & oh)", lines[0].text)
        assertEquals(listOf(1000L, 1500L, 1800L, 2500L), lines[0].words.map { it.startMs })
        assertEquals("Just a line", lines[1].text)
        assertEquals(4000L, lines[1].startMs)
    }

    @Test
    fun picksTheSameRecordingWithTheMostTiming() {
        fun hit(title: String, seconds: Int, synced: String?) =
            json("""{"trackName":"$title","artistName":"The Lanterns","duration":$seconds,"plainLyrics":"words","syncedLyrics":${synced?.let { "\"$it\"" }}}""")
        val results = listOf(
            hit("Northern Light", 200, null),
            hit("Northern Light (Live)", 200, "[00:01.00]Live"),
            hit("Northern Light", 215, "[00:01.00]Longer"),
            hit("Northern Light", 201, "[00:01.00]Right"),
        )
        assertEquals("Right", MusicLyrics.best(song, results)?.lines?.single()?.text)
        // The words of a longer recording are right, but not their times.
        val other = MusicLyrics.best(song, results.drop(2).take(1))
        assertEquals("words", other?.plain)
        assertTrue(other!!.lines.isEmpty())
        assertNull(MusicLyrics.best(song, results.subList(1, 2)))
    }

    @Test
    fun brokenLyricsfileFallsBackToLines() {
        val lyrics = MusicLyrics.fromLrclib(song, json("""{"duration":200,"syncedLyrics":"[00:01.00]Hello","lyricsfile":"lines: [{text: x}]"}"""))
        assertEquals("Hello", lyrics?.lines?.single()?.text)
    }

    @Test
    fun unisonMustBeTheSameSong() {
        val right = json("""{"song":"Northern Light","artist":"The Lanterns","format":"lrc","lyrics":"[00:01.00]Hello"}""")
        assertEquals("Hello", MusicLyrics.fromUnison(song, right)?.text)
        assertNull(MusicLyrics.fromUnison(song.copy(title = "Other"), right))
    }

    @Test
    fun wordsFillUpAsTheyAreSung() {
        val line = LyricLine("Hello you", 1000, 3000, listOf(LyricWord("Hello ", 1000, 2000), LyricWord("you", 2500)))
        assertEquals(0f, line.sungAt(500, null))
        assertEquals(2.5f, line.sungAt(1500, null))
        assertEquals(6f, line.sungAt(2200, null))
        assertEquals(7.5f, line.sungAt(2750, null))
        assertEquals(9f, line.sungAt(4000, null))
    }

    @Test
    fun clockIsSmoothWithAPlayerThatRoundsAndFollowsJumps() {
        val clock = LyricsClock()
        var last = -1L
        for (now in 0L..5000L step 16) {
            val shown = clock.at(now, true) { now / 250 * 250 }
            assertTrue(shown >= last - 80, "back from $last to $shown")
            assertTrue(shown in now - 300..now + 50, "$shown at $now")
            last = shown
        }
        assertEquals(60_000L, clock.at(5300, true) { 60_000 })
        assertEquals(60_000L, clock.at(5316, false) { 60_000 })
        assertEquals(60_000L, clock.at(9000, false) { 60_000 })
    }
}
