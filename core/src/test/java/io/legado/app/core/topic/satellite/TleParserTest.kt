package io.legado.app.core.topic.satellite

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * TLE 解析单测：正常两行根数、坏行（非数值列）、缺行（仅一行）、空文本四态兜底。
 */
class TleParserTest {

    private fun near(actual: Double, expected: Double, eps: Double) =
        assertTrue("期望 $expected，实得 $actual", abs(actual - expected) < eps)

    @Test
    fun `valid two line tle extracts elements and epoch`() {
        val t = TleParser.parse(
            SatelliteTestAssets.tleSample(0.05, 100.0, 0.0000721, 90.0, 270.0, 1.0027),
        )
        assertNotNull(t)
        checkNotNull(t)
        near(0.05, t.inclinationDeg, 1e-4)
        near(100.0, t.raanDeg, 1e-4)
        near(0.0000721, t.eccentricity, 1e-9)
        near(90.0, t.argPerigeeDeg, 1e-4)
        near(270.0, t.meanAnomalyDeg, 1e-4)
        near(1.0027, t.meanMotionRevPerDay, 1e-6)
        assertEquals(2026, t.epochYear)
        assertTrue(t.semiMajorAxisKm.isFinite() && t.semiMajorAxisKm > 0.0)
        assertTrue(t.epochUtcMillis > 0L)
    }

    @Test
    fun `bad non numeric inclination line returns null`() {
        val bad =
            "1 48901U 23001A   26341.50000000  .00000000  00000-0  00000-0 0  9990\n" +
                "2 48901 XXXXXXXX  100.000 0000721  90.000 270.000  1.00270000 99999"
        assertNull(TleParser.parse(bad))
    }

    @Test
    fun `missing second line returns null`() {
        assertNull(TleParser.parse("1 48901U 23001A   26341.50000000  .00000000  00000-0  00000-0 0  9990"))
    }

    @Test
    fun `blank text returns null`() {
        assertNull(TleParser.parse(""))
        assertNull(TleParser.parse("   \n  \n"))
    }
}
