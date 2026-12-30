package space.stecher.scanwatch.wpp

import org.junit.Assert.assertEquals
import org.junit.Test
import space.stecher.scanwatch.data.Activity
import space.stecher.scanwatch.data.AutoDetect
import space.stecher.scanwatch.data.WorkoutLog

class WorkoutLogTest {
    private fun minutes(start: Long, n: Int) = List(n) { Activity.Epoch(start + it * 60L, 60, 100.0, 80.0, 5.0, 4.0) }

    @Test fun consecutiveMarkedMinutesFormOneWatchTraining() {
        val e = minutes(0, 20)
        val w = WorkoutLog.fromWatch(e, e.associate { it.utc to 6 }).single()   // 6 = cycling
        assertEquals("Radfahren", w.type.name); assertEquals(0L, w.start); assertEquals(1200L, w.end)
        assertEquals(2000, w.steps); assertEquals(100.0, w.kcal, 1e-9)
        assertEquals(WorkoutLog.Source.WATCH, w.source)
    }

    @Test fun sleepMarksAndTypeChangesSplit() {
        val e = minutes(0, 30)
        val types = e.associate { it.utc to if (it.utc < 600) 37 else if (it.utc < 1200) 1 else 2 }
        val w = WorkoutLog.fromWatch(e, types)
        assertEquals(listOf("Gehen", "Laufen"), w.map { it.type.name })
    }

    @Test fun detectedSessionsOverlappingAWatchTrainingAreDropped() {
        val watch = WorkoutLog.fromWatch(minutes(0, 20), minutes(0, 20).associate { it.utc to 6 })
        val overlap = AutoDetect.Session(AutoDetect.Kind.WALK, 600, 1800, 20, 2000, 1500.0, 50.0)
        val later = AutoDetect.Session(AutoDetect.Kind.WALK, 5000, 6000, 15, 1500, 1100.0, 40.0)
        val all = WorkoutLog.all(watch, listOf(overlap, later))
        assertEquals(listOf(5000L, 0L), all.map { it.start })
    }

    @Test fun paceForWalkingSpeedForCycling() {
        val walk = WorkoutLog.Workout(space.stecher.scanwatch.data.Workouts.byId(1), 0, 1380, WorkoutLog.Source.DETECTED, 2000, 1600.0, 100.0)
        assertEquals(862.5, walk.paceSPerKm!!, 1e-9)          // 23 min for 1.6 km = 14:22 min/km
        val ride = WorkoutLog.Workout(space.stecher.scanwatch.data.Workouts.byId(6), 0, 3600, WorkoutLog.Source.WATCH, 0, 20000.0, 400.0)
        assertEquals(20.0, ride.speedKmh!!, 1e-9)
    }
}
