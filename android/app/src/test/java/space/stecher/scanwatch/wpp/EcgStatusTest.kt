package space.stecher.scanwatch.wpp

import org.junit.Assert.assertEquals
import org.junit.Test
import space.stecher.scanwatch.data.EcgStatus

class EcgStatusTest {
    /** Code 9 is what the watch reported for the user's normal ECG on 2026-11-04. */
    @Test fun codesMapLikeWithings() {
        assertEquals(EcgStatus.SINUS, EcgStatus.of(9))
        assertEquals(EcgStatus.AFIB, EcgStatus.of(11))
        assertEquals(EcgStatus.AFIB_HIGH_HR, EcgStatus.of(12))
        assertEquals(EcgStatus.NOISE, EcgStatus.of(5))
        assertEquals(EcgStatus.NOT_CLASSIFIED, EcgStatus.of(null))
        assertEquals(EcgStatus.NOT_CLASSIFIED, EcgStatus.of(3))
    }
}
