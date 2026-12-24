package tv.oboy.app.features.music

import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MusicAddonProtocolTest {
    private fun json(text: String) = musicJson.parseToJsonElement(text) as JsonObject
    private val base = "https://addon.example/secret"

    @Test
    fun acceptsEveryFormOfTheLink() {
        for (raw in listOf("$base/manifest.json", "$base/", " $base ", "addon.example/secret/MANIFEST.json")) {
            assertEquals(base, MusicAddonProtocol.normalizeBase(raw))
        }
        assertEquals("$base?key=1", MusicAddonProtocol.normalizeBase("$base/manifest.json?key=1"))
        assertEquals("$base/manifest.json?key=1", MusicAddonProtocol.manifestUrl("$base?key=1"))
    }

    @Test
    fun encodesIdsAsOnePathPart() {
        assertEquals("$base/stream/a%2Fb%3Fc?quality=LOSSLESS", musicUrl(base, listOf("stream", "a/b?c"), mapOf("quality" to "LOSSLESS")))
    }

    @Test
    fun tellsMusicAddonsFromFilmAddons() {
        assertTrue(MusicAddonProtocol.isMusicManifest(json("""{"id":"a","resources":["search","stream"]}""")))
        assertTrue(MusicAddonProtocol.isMusicManifest(json("""{"id":"a","resources":["stream"],"types":["track"]}""")))
        assertFalse(MusicAddonProtocol.isMusicManifest(json("""{"id":"a","resources":["catalog","meta","stream"],"types":["movie","series"]}""")))
        assertFalse(MusicAddonProtocol.isMusicManifest(json("""{"id":"a","resources":[{"name":"stream","types":["movie"]}],"types":["movie"]}""")))
    }

    @Test
    fun readsTheManifestAndKeepsWhatThePersonChose() {
        val manifest = json(
            """{"id":"a","name":"Tunes","version":"1.2","resources":["search","stream","catalog"],
            "catalogs":[{"id":"new","type":"album","name":"New albums"}],
            "settings":[{"key":"quality","default":"high","options":[{"value":"max","label":"Max"},{"value":"high"},{"value":"low"}]},{"key":"region","default":"GB"}]}""",
        )
        val addon = MusicAddonProtocol.parseManifest(base, manifest)
        assertEquals(listOf("max", "high", "low"), addon.qualityOptions.map { it.value })
        assertEquals("New albums", addon.catalogs.single().name)
        assertEquals(mapOf("quality" to "max", "region" to "GB"), MusicAddonProtocol.params(addon, MusicQuality.BEST))
        assertEquals("low", MusicAddonProtocol.params(addon, MusicQuality.DATA_SAVER)["quality"])

        val again = MusicAddonProtocol.parseManifest(base, manifest, addon.copy(enabled = false, pickedQuality = "high"))
        assertFalse(again.enabled)
        assertEquals("high", MusicAddonProtocol.params(again, MusicQuality.BEST)["quality"])
    }

    @Test
    fun refusesAddonsLockedToBitChord() {
        assertFailsWith<MusicAddonException> {
            MusicAddonProtocol.parseManifest(base, json("""{"id":"a","resources":["search","stream"],"bitchordAuth":true}"""))
        }
    }

    @Test
    fun readsSongsWithNumbersAndMillisecondLengths() {
        val track = MusicAddonProtocol.track("addon:x", json("""{"id":42,"title":"T","artist":"A","durationMs":215500,"artworkURL":"https://i/1.jpg"}"""))!!
        assertEquals("42", track.id)
        assertEquals(215, track.durationSec)
        assertNull(MusicAddonProtocol.track("addon:x", json("""{"title":"no id"}""")))
    }

    @Test
    fun readsStreams() {
        val addon = MusicAddon(base, "a", "Tunes")
        fun stream(text: String) = MusicAddonProtocol.stream(addon, json(text))
        assertEquals("application/dash+xml", stream("""{"url":"https://s/1","format":"dash"}""")?.mimeType)
        assertEquals("application/x-mpegURL", stream("""{"url":"https://s/1","manifest":"hls"}""")?.mimeType)
        val flac = stream("""{"url":"https://s/1.flac","codec":"flac","sampleRate":44100,"bitDepth":16,"encrypted":false}""")!!
        assertNull(flac.mimeType)
        assertEquals("FLAC · 16-bit · 44.1 kHz", flac.quality)
        assertNull(stream("""{"url":"https://s/1","encrypted":"widevine"}"""))
        assertNull(stream("""{"error":"not available"}"""))
    }

    @Test
    fun readsTheBuiltInCatalogue() {
        val track = MusicCatalogue.track(
            json("""{"id":3135556,"title":"Harder","duration":224,"preview":"https://p/1.mp3","artist":{"id":27,"name":"Daft Punk"},"album":{"title":"Discovery","cover_big":"https://c/1.jpg"}}"""),
        )!!
        assertEquals(MusicTrack(CATALOGUE_SOURCE, "3135556", "Harder", "Daft Punk", "Discovery", 224, "https://c/1.jpg", artistId = "27", previewUrl = "https://p/1.mp3"), track)
        assertNull(track.forStorage().previewUrl)
    }

    @Test
    fun asksABusyAddonAgainButNotForever() {
        assertEquals(5_000, MusicAddonProtocol.retryDelayMs(503, 5, 1))
        assertEquals(15_000, MusicAddonProtocol.retryDelayMs(429, 600, 1))
        assertEquals(4_000, MusicAddonProtocol.retryDelayMs(502, null, 2))
        assertEquals(2_000, MusicAddonProtocol.retryDelayMs(null, null, 1))
        assertEquals(null, MusicAddonProtocol.retryDelayMs(503, 5, 3))
        assertEquals(null, MusicAddonProtocol.retryDelayMs(403, null, 1))
    }

    @Test
    fun triesOtherQualitiesWhenThereIsNoLossless() {
        val plain = MusicAddon(url = "https://a.example", id = "a", name = "A")
        assertEquals(listOf("LOSSLESS", "HIGH"), MusicAddonProtocol.qualities(plain, MusicQuality.BEST))
        val options = plain.copy(qualityOptions = listOf("flac", "320", "128").map { MusicQualityOption(it, it) })
        assertEquals(listOf("flac", "320", "128"), MusicAddonProtocol.qualities(options, MusicQuality.BEST))
        assertEquals(listOf("320", "128", "flac"), MusicAddonProtocol.qualities(options.copy(pickedQuality = "320"), MusicQuality.BEST))
    }

    @Test
    fun tellsLosslessFromLossy() {
        assertEquals(true, MusicAddonProtocol.isLossless("FLAC 16-bit 44.1 kHz"))
        assertEquals(true, MusicAddonProtocol.isLossless("HI_RES"))
        assertEquals(false, MusicAddonProtocol.isLossless("mp3 320kbps"))
        assertEquals(false, MusicAddonProtocol.isLossless("AAC"))
        assertEquals(null, MusicAddonProtocol.isLossless("Original"))
        val plain = MusicAddon(url = "https://a.example", id = "a", name = "A")
        assertEquals(listOf("LOSSLESS"), MusicAddonProtocol.qualities(plain, MusicQuality.LOSSLESS_ONLY))
    }
}
