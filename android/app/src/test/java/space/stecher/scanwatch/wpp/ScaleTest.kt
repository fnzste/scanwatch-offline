package space.stecher.scanwatch.wpp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import space.stecher.scanwatch.data.MetricScale
import space.stecher.scanwatch.data.MetricScale.Level
import space.stecher.scanwatch.data.MetricScale.Zone

class ScaleTest {
    private val temp = MetricScale(34.0, 40.0, 37.0, "Richtwert",
        listOf(Zone(38.0, 39.0, Level.WARN, "Fieber"), Zone(39.0, 50.0, Level.ALERT, "hohes Fieber")))

    @Test fun fitOnlyWidens() {
        assertEquals(temp, temp.fit(listOf(36.5, 37.2)))
        val w = temp.fit(listOf(33.0, 41.0))
        assertEquals(33.0 - 0.3, w.min, 1e-9); assertEquals(41.0 + 0.3, w.max, 1e-9)
    }

    @Test fun fracIsClamped() {
        assertEquals(0.5f, temp.frac(37.0), 1e-6f)
        assertEquals(0f, temp.frac(20.0), 0f); assertEquals(1f, temp.frac(45.0), 0f)
    }

    @Test fun zoneOfPicksTheBand() {
        assertNull(temp.zoneOf(37.5))
        assertEquals(Level.WARN, temp.zoneOf(38.2)!!.level)
        assertEquals(Level.ALERT, temp.zoneOf(39.0)!!.level)
    }
}
