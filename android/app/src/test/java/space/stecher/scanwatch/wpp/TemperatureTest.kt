package space.stecher.scanwatch.wpp

import org.junit.Assert.assertEquals
import org.junit.Test
import space.stecher.scanwatch.data.Store
import space.stecher.scanwatch.data.Temperature

class TemperatureTest {
    @Test fun noDataTonight() = assertEquals(Temperature.NO_DATA, Temperature.status(listOf(null, 36.8, 36.9)))

    @Test fun usualWithoutBaseline() = assertEquals(Temperature.USUAL, Temperature.status(listOf(38.5, 36.8, null, null)))

    @Test fun usualNight() = assertEquals(Temperature.USUAL, Temperature.status(listOf(37.0) + List(15) { 36.9 }))

    @Test fun elevatedNight() {
        // baseline 36.9; tonight 38.2 → deviation 1.3, CUSUM 1.1 > 0.4, above 37.8 → elevated
        assertEquals(Temperature.ELEVATED, Temperature.status(listOf(38.2) + List(15) { 36.9 }))
    }

    @Test fun highButUsualForThisPerson() {
        // always around 37.9: above 37.8 but no deviation from the own baseline
        assertEquals(Temperature.USUAL, Temperature.status(listOf(37.95) + List(15) { 37.9 }))
    }

    @Test fun nightMaxUsesFirstTwoHours() {
        val start = 1_000_000L
        val pts = (0 until 10).map { Store.Point(start + it * 600L, 36.0 + it * 0.1) } +      // first 100 min: 36.0 … 36.9
            (0 until 20).map { Store.Point(start + 3 * 3600 + it * 600L, 36.5) }
        val n = Temperature.nightValues(pts, start)!!
        assertEquals(36.85, n.max, 1e-9)                                                     // index 8 (p90) and 9 → 36.8, 36.9
    }
}
