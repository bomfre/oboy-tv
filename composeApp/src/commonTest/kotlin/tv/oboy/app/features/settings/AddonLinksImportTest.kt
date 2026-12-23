package tv.oboy.app.features.settings

import kotlin.test.Test
import kotlin.test.assertEquals

class AddonLinksImportTest {
    @Test
    fun findsManifestLinksInTextAndJson() {
        val text = """
            Torrentio https://torrentio.strem.fun/manifest.json
            ["stremio://v3-cinemeta.strem.io/manifest.json", "https://opensubtitles-v3.strem.io/manifest.json"]
            see https://example.com/page.html for help
        """.trimIndent()
        assertEquals(
            listOf(
                "https://torrentio.strem.fun/manifest.json",
                "https://v3-cinemeta.strem.io/manifest.json",
                "https://opensubtitles-v3.strem.io/manifest.json",
            ),
            addonLinksIn(text),
        )
    }
}
