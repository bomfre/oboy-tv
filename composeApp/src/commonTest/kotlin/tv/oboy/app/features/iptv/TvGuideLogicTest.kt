package tv.oboy.app.features.iptv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TvGuideLogicTest {
    private val hour = 3600L
    private fun p(title: String, from: Long, to: Long) = LiveProgramme(title = title, startSec = from, endSec = to)

    @Test
    fun slotsCoverTheWholeTimeWithoutHolesOrOverlaps() {
        val broken = listOf(
            p("late", 10 * hour, 11 * hour), p("early", hour, 3 * hour), p("overlap", 2 * hour, 4 * hour),
            p("again", hour, 3 * hour), p("no length", 5 * hour, 5 * hour),
        )
        val slots = TvGuideLogic.slots(broken, 0, 12 * hour)
        assertEquals(0L, slots.first().startSec)
        assertEquals(12 * hour, slots.last().endSec)
        slots.zipWithNext().forEach { (a, b) -> assertEquals(a.endSec, b.startSec) }
        assertTrue(slots.all { it.endSec > it.startSec })
        assertEquals(listOf("early", "overlap", "late"), slots.mapNotNull { it.programme?.title })
    }

    @Test
    fun aChannelWithoutGuideStillHasBoxesToMoveThrough() {
        val slots = TvGuideLogic.slots(emptyList(), hour, 6 * hour)
        assertTrue(slots.size > 1)
        assertTrue(slots.all { it.programme == null })
    }

    @Test
    fun movingStopsAtTheEndsAndKeepsNowOnTheRunningProgramme() {
        val slots = TvGuideLogic.slots(listOf(p("a", 0, hour), p("b", hour, 2 * hour), p("c", 2 * hour, 3 * hour)), 0, 3 * hour)
        val now = hour + 600
        assertEquals(now, TvGuideLogic.move(slots, 0, 1, now))
        assertEquals(2 * hour, TvGuideLogic.move(slots, now, 1, now))
        assertNull(TvGuideLogic.move(slots, 2 * hour, 1, now))
        assertNull(TvGuideLogic.move(slots, 0, -1, now))
    }

    @Test
    fun theTimelineMovesOnlyWhenTheHighlightLeavesIt() {
        val span = 3 * hour
        val near = GuideSlot(null, hour, 2 * hour)
        assertEquals(0L, TvGuideLogic.viewStart(near, hour, 0, span, 0))
        val far = GuideSlot(null, 5 * hour, 6 * hour)
        val moved = TvGuideLogic.viewStart(far, 5 * hour, 0, span, 0)
        assertTrue(far.startSec >= moved && far.startSec < moved + span)
        assertEquals(hour, TvGuideLogic.viewStart(near, hour, 5 * hour, span, 0))
        assertEquals(2 * hour, TvGuideLogic.viewStart(near, hour, 5 * hour, span, 2 * hour))
    }
}
