package space.stecher.scanwatch.wpp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import space.stecher.scanwatch.data.Activity
import space.stecher.scanwatch.data.AutoDetect
import space.stecher.scanwatch.data.AutoDetect.Kind

class AutoDetectTest {
    private fun minutes(start: Long, n: Int, steps: Double, met: Double? = null) =
        List(n) { Activity.Epoch(start + it * 60L, 60, steps, steps * 0.75, 1.0, met) }

    @Test fun walkOfTwelveMinutesIsDetected() {
        val s = AutoDetect.detect(minutes(1000, 12, 100.0))
        assertEquals(1, s.size); assertEquals(Kind.WALK, s[0].kind); assertEquals(12, s[0].activeMinutes)
        assertEquals(1000L, s[0].start); assertEquals(1000L + 12 * 60, s[0].end); assertEquals(1200, s[0].steps)
    }

    @Test fun shortWalksAreIgnored() = assertTrue(AutoDetect.detect(minutes(1000, 9, 100.0)).isEmpty())

    @Test fun runningCadenceIsRun() = assertEquals(Kind.RUN, AutoDetect.detect(minutes(0, 15, 160.0)).single().kind)

    @Test fun highMetWithoutStepsIsOther() = assertEquals(Kind.OTHER, AutoDetect.detect(minutes(0, 20, 5.0, met = 6.5)).single().kind)

    @Test fun gapsUpToTwoMinutesAreBridgedLongerGapsSplit() {
        val bridged = minutes(0, 6, 100.0) + minutes(6 * 60L + 120, 6, 100.0)
        assertEquals(1, AutoDetect.detect(bridged).size)
        val split = minutes(0, 6, 100.0) + minutes(6 * 60L + 180, 6, 100.0)
        assertTrue(AutoDetect.detect(split).isEmpty())
    }

    @Test fun aggregatedQuietEpochsNeverCount() =
        assertTrue(AutoDetect.detect(listOf(Activity.Epoch(0, 3600, 2000.0, 0.0, 0.0, 1.2))).isEmpty())

    @Test fun disabledKindsAreFilteredOut() {
        val s = AutoDetect.Settings(kinds = setOf(Kind.RUN))
        assertTrue(AutoDetect.detect(minutes(0, 12, 100.0), s).isEmpty())
        assertTrue(AutoDetect.detect(minutes(0, 12, 100.0), AutoDetect.Settings(enabled = false)).isEmpty())
    }
}
