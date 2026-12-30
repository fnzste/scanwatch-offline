package space.stecher.scanwatch.wpp

import org.junit.Assert.assertEquals
import org.junit.Test
import space.stecher.scanwatch.ancs.CallTracker
import space.stecher.scanwatch.ancs.CallTracker.Action.Post
import space.stecher.scanwatch.ancs.CallTracker.Action.Remove
import space.stecher.scanwatch.ancs.CallTracker.State.IDLE
import space.stecher.scanwatch.ancs.CallTracker.State.OFFHOOK
import space.stecher.scanwatch.ancs.CallTracker.State.RINGING

class CallTrackerTest {
    @Test fun answeredCallIsRemoved() {
        val t = CallTracker()
        assertEquals(listOf(Post("call-ringing", 1, "Anna")), t.onState(RINGING, "Anna"))
        assertEquals(listOf(Remove("call-ringing")), t.onState(OFFHOOK, null))
        assertEquals(emptyList<Any>(), t.onState(IDLE, null))
    }

    @Test fun unansweredCallBecomesMissed() {
        val t = CallTracker()
        t.onState(RINGING, "+49 170 1234567")
        assertEquals(listOf(Remove("call-ringing"), Post("call-missed-1", 2, "+49 170 1234567")), t.onState(IDLE, null))
    }

    @Test fun numberArrivingLateUpdatesTheCall() {
        val t = CallTracker()
        assertEquals(listOf(Post("call-ringing", 1, "Unbekannter Anrufer")), t.onState(RINGING, null))
        assertEquals(listOf(Post("call-ringing", 1, "Anna")), t.onState(RINGING, "Anna"))
        assertEquals(emptyList<Any>(), t.onState(RINGING, null))     // duplicate broadcast
        assertEquals(emptyList<Any>(), t.onState(RINGING, "Anna"))   // same caller again: no second call on the watch
    }

    @Test fun outgoingCallIsIgnored() {
        val t = CallTracker()
        assertEquals(emptyList<Any>(), t.onState(OFFHOOK, "Bob"))
        assertEquals(emptyList<Any>(), t.onState(IDLE, null))
    }

    @Test fun missedCallsKeepSeparateKeys() {
        val t = CallTracker()
        t.onState(RINGING, "A"); val a = t.onState(IDLE, null)
        t.onState(RINGING, "B"); val b = t.onState(IDLE, null)
        assertEquals("call-missed-1", (a[1] as Post).key); assertEquals("call-missed-2", (b[1] as Post).key)
        assertEquals("B", (b[1] as Post).caller)
    }
}
