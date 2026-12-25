package tv.oboy.app.features.iptv

/** One box in the guide: a programme, or an empty stretch where the guide has nothing. */
internal data class GuideSlot(val programme: LiveProgramme?, val startSec: Long, val endSec: Long)

/** How the highlight moves through the guide of the TV interface. Times are epoch seconds. */
internal object TvGuideLogic {
    const val HALF_HOUR = 30 * 60L
    private const val EMPTY_SLOT = 2 * 3600L

    fun halfHour(sec: Long): Long = sec - sec.mod(HALF_HOUR)

    /** Every stretch between [from] and [to], with no holes and no overlaps, so the arrows always have a next box. */
    fun slots(programmes: List<LiveProgramme>, from: Long, to: Long): List<GuideSlot> {
        val out = mutableListOf<GuideSlot>()
        var at = from
        fun fillUntil(end: Long) {
            while (at < end) {
                val next = minOf(at - at.mod(EMPTY_SLOT) + EMPTY_SLOT, end)
                out += GuideSlot(null, at, next)
                at = next
            }
        }
        for (p in programmes.sortedBy { it.startSec }) {
            val start = maxOf(p.startSec, at)
            val end = minOf(p.endSec, to)
            // Broken guides repeat programmes or give them no length.
            if (end <= start) continue
            fillUntil(start)
            out += GuideSlot(p, start, end)
            at = end
        }
        fillUntil(to)
        return out
    }

    fun slotAt(slots: List<GuideSlot>, sec: Long): GuideSlot? =
        slots.firstOrNull { sec >= it.startSec && sec < it.endSec } ?: if (slots.isEmpty()) null else if (sec < slots.first().startSec) slots.first() else slots.last()

    /** Where the highlight is after moving one box left (-1) or right (+1), or null at the end of the guide. */
    fun move(slots: List<GuideSlot>, cursor: Long, delta: Int, nowSec: Long): Long? {
        val index = slots.indexOf(slotAt(slots, cursor))
        val next = slots.getOrNull(index + delta) ?: return null
        // On the programme that is on now, up and down should stay at "now".
        return if (nowSec >= next.startSec && nowSec < next.endSec) nowSec else next.startSec
    }

    /** The first time shown on the timeline, moved only as far as needed for [slot] to be readable. */
    fun viewStart(slot: GuideSlot, cursor: Long, current: Long, span: Long, first: Long): Long {
        // A long film that began before the timeline is fine as long as part of it shows.
        val shown = maxOf(slot.startSec, minOf(cursor, current))
        val wanted = minOf(slot.endSec, slot.startSec + HALF_HOUR * 2)
        return when {
            shown < current -> halfHour(shown)
            slot.startSec >= current && wanted > current + span -> halfHour(slot.startSec) - HALF_HOUR
            else -> current
        }.coerceAtLeast(first)
    }
}
