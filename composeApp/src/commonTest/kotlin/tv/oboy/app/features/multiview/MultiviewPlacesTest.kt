package tv.oboy.app.features.multiview

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MultiviewPlacesTest {
    @Test
    fun everyLayoutKeepsPicturesOnScreenApartAndInShape() {
        for (layout in MultiviewLayout.entries) for (count in 1..Multiview.MAX_TILES) {
            val places = multiviewPlaces(layout, count)
            assertEquals(count, places.size)
            places.forEach { p ->
                assertTrue(p.x >= -0.001f && p.y >= -0.001f && p.x + p.w <= 1.001f && p.y + p.h <= 1.001f, "$layout $count $p")
                assertTrue(abs(p.w - p.h) < 0.001f, "$layout $count $p keeps the shape of the screen")
            }
            for (a in places.indices) for (b in a + 1 until places.size) {
                val p = places[a]
                val q = places[b]
                val apart = p.x + p.w <= q.x + 0.001f || q.x + q.w <= p.x + 0.001f || p.y + p.h <= q.y + 0.001f || q.y + q.h <= p.y + 0.001f
                assertTrue(apart, "$layout $count: $a and $b overlap")
            }
        }
    }

    @Test
    fun theFirstPictureIsTheBigOne() {
        listOf(MultiviewLayout.BIG_TOP, MultiviewLayout.BIG_LEFT).forEach { layout ->
            val places = multiviewPlaces(layout, 4)
            assertTrue(places.drop(1).all { it.w < places.first().w })
        }
    }
}
