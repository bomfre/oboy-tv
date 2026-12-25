package tv.oboy.app.desktop.input

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PadKeysTest {
    private fun down(b: PadButton) = PadKeys.Press(b, true)
    private fun up(b: PadButton) = PadKeys.Press(b, false)

    @Test
    fun arrowsRepeatWhileHeldAndOkDoesNot() {
        val keys = PadKeys(firstRepeatMs = 400, repeatMs = 100)
        assertEquals(listOf(down(PadButton.DOWN)), keys.update(setOf(PadButton.DOWN), 0))
        assertEquals(emptyList(), keys.update(setOf(PadButton.DOWN), 300))
        assertEquals(listOf(down(PadButton.DOWN)), keys.update(setOf(PadButton.DOWN), 400))
        assertEquals(emptyList(), keys.update(setOf(PadButton.DOWN), 450))
        assertEquals(listOf(down(PadButton.DOWN)), keys.update(setOf(PadButton.DOWN), 500))
        assertEquals(listOf(up(PadButton.DOWN), down(PadButton.A)), keys.update(setOf(PadButton.A), 600))
        // Held OK stays one press, so holding it opens the options.
        assertEquals(emptyList(), keys.update(setOf(PadButton.A), 2_000))
        assertEquals(listOf(up(PadButton.A)), keys.update(emptySet(), 2_100))
    }

    @Test
    fun theStickCountsOnlyWhenPushedClearly() {
        assertNull(stickDirection(0.2f, -0.3f))
        assertEquals(PadButton.LEFT, stickDirection(-0.9f, 0.4f))
        assertEquals(PadButton.UP, stickDirection(0.1f, 0.8f))
        assertEquals(PadButton.DOWN, stickDirection(0f, -1f))
    }
}
