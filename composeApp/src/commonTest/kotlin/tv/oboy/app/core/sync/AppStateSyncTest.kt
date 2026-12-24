package tv.oboy.app.core.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AppStateSyncTest {
    private fun plan(mine: String?, account: AppStateRow?, mark: AppStateMark? = null, key: String = "home.style") =
        planAppState(listOf(key), { mine }, listOfNotNull(account), mark?.let { mapOf(key to it) }.orEmpty())

    private fun row(value: String?, at: String = "2", key: String = "home.style") = AppStateRow(key, value, at)
    private fun mark(value: String?, at: String = "1") = AppStateMark(appStateHash(value), at)

    @Test
    fun `a choice only this device has is sent`() {
        val plan = plan("SPORTS", null)
        assertEquals(mapOf<String, String?>("home.style" to "SPORTS"), plan.push)
        assertTrue(plan.apply.isEmpty())
    }

    @Test
    fun `a change made elsewhere is applied and not sent back`() {
        val plan = plan("old", row("new"), mark("old"))
        assertEquals("new", plan.apply.single().value)
        assertTrue(plan.push.isEmpty())
        assertEquals(mark("new", "2"), plan.marks["home.style"])
    }

    @Test
    fun `a change made here is sent`() {
        val plan = plan("mine", row("old", "1"), mark("old"))
        assertEquals("mine", plan.push["home.style"])
        assertTrue(plan.apply.isEmpty())
    }

    @Test
    fun `clearing a choice here is sent as empty`() {
        val plan = plan(null, row("old", "1"), mark("old"))
        assertTrue("home.style" in plan.push && plan.push["home.style"] == null)
    }

    @Test
    fun `clearing a choice elsewhere clears it here`() {
        val plan = plan("old", row(null), mark("old"))
        assertEquals(null, plan.apply.single().value)
        assertTrue(plan.push.isEmpty())
    }

    @Test
    fun `on a first meeting the account wins a single choice`() {
        val plan = plan("REGULAR", row("SPORTS"))
        assertEquals("SPORTS", plan.apply.single().value)
        assertTrue(plan.push.isEmpty())
    }

    @Test
    fun `on a first meeting favourites from both are kept`() {
        val key = "iptv.live.favourites"
        val plan = plan("b\nc", row("a\nb", key = key), key = key)
        assertEquals("a\nb\nc", plan.apply.single().value)
        assertEquals("a\nb\nc", plan.push[key])
    }

    @Test
    fun `folders and saved titles from both are joined`() {
        assertEquals(
            """{"News":["1","2","3"],"Kids":["9"]}""",
            joinAppState("iptv.live.folders", """{"News":["1","2"]}""", """{"News":["2","3"],"Kids":["9"]}"""),
        )
        assertEquals(
            """[{"id":"a","n":1},{"id":"b"}]""",
            joinAppState("watchlater.p1", """[{"id":"a","n":1}]""", """[{"id":"a","n":2},{"id":"b"}]"""),
        )
    }

    @Test
    fun `liked songs from both are joined and the source tells equal ids apart`() {
        assertEquals(
            """{"liked":[{"id":"1","source":"a"},{"id":"1","source":"b"}]}""",
            joinAppState("music.library", """{"liked":[{"id":"1","source":"a"}]}""", """{"liked":[{"id":"1","source":"a"},{"id":"1","source":"b"}]}"""),
        )
    }
}
