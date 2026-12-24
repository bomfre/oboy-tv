package tv.oboy.app.features.updater

import kotlin.test.Test
import kotlin.test.assertEquals

class ChangelogTest {
    @Test
    fun readsHeadingsAndPointsAndLeavesOutWhichFileToInstall() {
        val lines = parseChangelog("## 1.4.0\r\n\r\n### New\r\n- Music **offline**\r\n\r\n$INSTALL_HEADING\r\n- Android: a file")
        assertEquals(
            listOf(ChangelogLine.Version("1.4.0"), ChangelogLine.Heading("New"), ChangelogLine.Point("Music offline")),
            lines,
        )
    }
}
