package com.beatraxus.app.repository

import com.beatraxus.app.engine.aieq.AiEqDeviceCorrection
import java.io.File
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checks the bundled headphone / IEM list itself: size, unique names, sane filters, and that models are findable. */
class AutoEqAssetTest {

    private val entries: JSONArray by lazy {
        // Unit tests run from the module directory (app/).
        JSONArray(File("src/main/assets/autoeq_profiles.json").readText())
    }
    private val names: List<String> by lazy { List(entries.length()) { entries.getJSONObject(it).getString("name") } }

    @Test fun listHasMoreThanFiveHundredInEarMonitors() {
        val inEar = (0 until entries.length()).count { entries.getJSONObject(it).optString("cat") == "in-ear" }
        assertTrue("in-ear entries: $inEar", inEar > 500)
    }

    @Test fun namesAreUnique() {
        assertEquals(names.size, names.map { it.lowercase() }.toSet().size)
    }

    @Test fun everyEntryHasUsableFilters() {
        for (i in 0 until entries.length()) {
            val e = entries.getJSONObject(i)
            val bands = e.getJSONArray("bands")
            assertTrue("${e.getString("name")} has no filters", bands.length() in 1..32)
            for (j in 0 until bands.length()) {
                val b = bands.getJSONObject(j)
                val freq = b.optDouble("freq", 0.0)
                assertTrue("${e.getString("name")}: bad frequency $freq", freq in 10.0..24000.0 || b.has("adjust"))
                val type = b.optString("type")
                assertTrue("${e.getString("name")}: bad type $type", type == "" || type == "LS" || type == "HS")
            }
        }
    }

    @Test fun kefineKleanIsInTheListAsAnIem() {
        val index = AiEqDeviceCorrection.bestMatch("Kefine Klean", names)
        assertTrue(index != null)
        assertEquals("KEFINE Klean", names[index!!])
        assertEquals("in-ear", entries.getJSONObject(index).optString("cat"))
    }

    @Test fun everyNameFindsItself() {
        for (n in names) {
            val i = AiEqDeviceCorrection.bestMatch(n, names)
            assertTrue("$n -> ${i?.let { names[it] }}", i != null && names[i].equals(n, ignoreCase = true))
        }
    }
}
