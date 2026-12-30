package space.stecher.scanwatch.wpp

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import space.stecher.scanwatch.data.Store

class StoreFieldTest {
    // Same layout as Store.objJson: {"type":…,"name":…,"fields":{…}}
    private val json = JSONObject().put("type", 2337).put("name", "VasistasHrv")
        .put("fields", JSONObject().put("hrv", 7).put("hr", 61).put("rmssd", 42.5).put("temperature", -1250)
            .put("blob", "0a0b").put("list", org.json.JSONArray(listOf(1, 2)))).toString()

    @Test fun exactKeyOnly() {
        assertEquals(61.0, Store.numberField(json, "hr")!!, 0.0)       // not "hrv"
        assertEquals(7.0, Store.numberField(json, "hrv")!!, 0.0)
    }
    @Test fun decimalsAndNegatives() {
        assertEquals(42.5, Store.numberField(json, "rmssd")!!, 0.0)
        assertEquals(-1250.0, Store.numberField(json, "temperature")!!, 0.0)
    }
    @Test fun missingOrNonNumeric() {
        assertNull(Store.numberField(json, "spo2"))
        assertNull(Store.numberField(json, "blob"))
        assertNull(Store.numberField(json, "type"))                    // top-level keys are not fields
        assertNull(Store.numberField("""{"type":1,"raw":"00"}""", "hr"))
    }
}
