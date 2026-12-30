package space.stecher.scanwatch.wpp

import org.junit.Assert.assertEquals
import org.junit.Test
import space.stecher.scanwatch.data.Workouts

class WorkoutsTest {
    @Test fun idsAreUnique() = assertEquals(Workouts.ALL.size, Workouts.ALL.map { it.id }.toSet().size)

    @Test fun walkAndRunShowPaceAndCyclingShowsSpeed() {
        assertEquals(2, Workouts.byId(1).faceMode); assertEquals(2, Workouts.byId(2).faceMode); assertEquals(3, Workouts.byId(6).faceMode)
    }

    @Test fun unknownIdsKeepTheirId() = assertEquals("Training 999", Workouts.byId(999).name)
}
