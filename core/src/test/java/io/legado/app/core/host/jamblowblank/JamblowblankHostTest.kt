package io.legado.app.core.host.jamblowblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JamblowblankHostTest {

    private fun spec(diameter: Double, speed: Double, area: Double) =
        BlankFanSpec(diameterM = diameter, speedRpm = speed, ductAreaM2 = area)

    @Test
    fun emptyFan_kindEmptyFan() {
        val host = JamblowblankHost()
        val result = host.inspect(spec(0.0, 0.0, 0.0))
        assertEquals(BlankKind.EMPTY_FAN, result.kind)
        assertTrue(result.fallbackUsed)
    }

    @Test
    fun zeroSpeed_kindZeroSpeed() {
        val host = JamblowblankHost()
        val result = host.inspect(spec(0.6, 0.0, 0.25))
        assertEquals(BlankKind.ZERO_SPEED, result.kind)
    }

    @Test
    fun negativeDiameter_kindNegative() {
        val host = JamblowblankHost()
        val result = host.inspect(spec(-0.3, 240.0, 0.25))
        assertEquals(BlankKind.NEGATIVE_DIAMETER, result.kind)
    }

    @Test
    fun allNan_kindAllNan() {
        val host = JamblowblankHost()
        val result = host.inspect(spec(Double.NaN, Double.NaN, Double.NaN))
        assertEquals(BlankKind.ALL_NAN, result.kind)
    }

    @Test
    fun extremeHuge_kindHuge() {
        val host = JamblowblankHost()
        val result = host.inspect(spec(0.6, 2e15, 0.25))
        assertEquals(BlankKind.EXTREME_HUGE, result.kind)
    }

    @Test
    fun extremeTiny_kindTiny() {
        val host = JamblowblankHost()
        val result = host.inspect(spec(1e-13, 240.0, 0.25))
        assertEquals(BlankKind.EXTREME_TINY, result.kind)
    }

    @Test
    fun normalInput_kindNormal() {
        val host = JamblowblankHost()
        val result = host.inspect(spec(0.6, 240.0, 0.25))
        assertEquals(BlankKind.NORMAL, result.kind)
        assertFalse(result.fallbackUsed)
    }

    @Test
    fun repairedValuesNeverNull() {
        val host = JamblowblankHost()
        val result = host.inspect(spec(Double.NaN, Double.NaN, Double.NaN))
        assertNotNull(result.repairedDiameter)
        assertNotNull(result.repairedSpeed)
        assertNotNull(result.repairedArea)
        assertTrue(result.repairedDiameter.isFinite())
    }

    @Test
    fun nan_repairedToDefault() {
        val host = JamblowblankHost()
        val result = host.inspect(spec(Double.NaN, Double.NaN, Double.NaN))
        assertEquals(JamblowblankHost.DEFAULT_DIAMETER, result.repairedDiameter, 1e-9)
        assertEquals(JamblowblankHost.DEFAULT_SPEED, result.repairedSpeed, 1e-9)
        assertEquals(JamblowblankHost.DEFAULT_AREA, result.repairedArea, 1e-9)
    }

    @Test
    fun negativeDiameter_repairedToDefault() {
        val host = JamblowblankHost()
        val result = host.inspect(spec(-0.3, 240.0, 0.25))
        assertEquals(JamblowblankHost.DEFAULT_DIAMETER, result.repairedDiameter, 1e-9)
    }

    @Test
    fun huge_clampedToUpperBound() {
        val host = JamblowblankHost()
        val result = host.inspect(spec(0.6, 2e15, 0.25))
        assertEquals(JamblowblankHost.SPEED_MAX, result.repairedSpeed, 1e-9)
    }

    @Test
    fun tiny_raisedToLowerBound() {
        val host = JamblowblankHost()
        val result = host.inspect(spec(1e-13, 240.0, 0.25))
        assertEquals(JamblowblankHost.DIAMETER_MIN, result.repairedDiameter, 1e-9)
    }

    @Test
    fun repeatedInspect_idempotent() {
        val host = JamblowblankHost()
        val spec = spec(0.6, 240.0, 0.25)
        val first = host.inspect(spec)
        val second = host.inspect(spec)
        assertEquals(first.kind, second.kind)
        assertEquals(first.repairedDiameter, second.repairedDiameter, 1e-9)
    }

    @Test
    fun reset_restoresEmpty() {
        val host = JamblowblankHost()
        host.inspect(spec(0.6, 240.0, 0.25))
        host.dispatch(JamblowblankAction.Reset)
        assertEquals(0, host.stats().inspectCount)
        assertFalse(host.report().valid)
    }

    @Test
    fun sixFallbacks_allReturnDeterminedObject() {
        val host = JamblowblankHost()
        val cases = listOf(
            spec(0.0, 0.0, 0.0),
            spec(0.6, 0.0, 0.25),
            spec(-0.3, 240.0, 0.25),
            spec(Double.NaN, Double.NaN, Double.NaN),
            spec(0.6, 2e15, 0.25),
            spec(1e-13, 240.0, 0.25),
        )
        cases.forEach {
            val result = host.inspect(it)
            assertNotNull(result)
            assertNotNull(result.kind)
            assertTrue(result.repairedDiameter.isFinite())
            assertTrue(result.repairedSpeed.isFinite())
            assertTrue(result.repairedArea.isFinite())
        }
    }

    @Test
    fun fallbackCount_recorded() {
        val host = JamblowblankHost()
        host.inspect(spec(0.0, 0.0, 0.0))
        host.inspect(spec(0.6, 240.0, 0.25))
        val stats = host.stats()
        assertEquals(2, stats.inspectCount)
        assertEquals(1, stats.fallbackCount)
        assertEquals(1, stats.normalCount)
    }

    @Test
    fun `tiny speed raised to minimum`() {
        val host = JamblowblankHost()
        val result = host.inspect(spec(0.6, 1e-13, 0.25))
        assertEquals(JamblowblankHost.SPEED_MIN, result.repairedSpeed, 1e-9)
    }

    @Test
    fun `huge area clamped to maximum`() {
        val host = JamblowblankHost()
        val result = host.inspect(spec(0.6, 240.0, 2e15))
        assertEquals(JamblowblankHost.AREA_MAX, result.repairedArea, 1e-9)
    }

    @Test
    fun `stats entry count and repaired field count`() {
        val host = JamblowblankHost()
        host.inspect(spec(Double.NaN, Double.NaN, Double.NaN))
        val stats = host.stats()
        assertEquals(3, stats.entryCount)
        assertEquals(3, stats.repairedFieldCount)
    }

    @Test
    fun `dispatch inspect action produces report`() {
        val host = JamblowblankHost()
        val result = host.dispatch(JamblowblankAction.Inspect(spec(0.6, 240.0, 0.25)))
        assertEquals(BlankKind.NORMAL, result.kind)
        assertTrue(result.valid)
    }

    @Test
    fun `repaired entries carry three fields`() {
        val host = JamblowblankHost()
        host.inspect(spec(-0.3, 240.0, 0.25))
        assertEquals(3, host.repairedEntries().size)
    }
}
