package io.legado.app.core.host.jarkeep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底纯 JVM 单测：六类异常各返确定对象，无 null 无异常，断言均为具体值。
 */
class JarKeepHostTest {

    private fun host() = JarKeepHost()

    private fun guard(h: JarKeepHost, weight: Double, moisture: Double, diameter: Double) {
        h.dispatch(GuardEvent.Guard(freshWeight = weight, moisture = moisture, diameter = diameter, nowMs = 0L))
    }

    @Test
    fun `initial state unresolved with neutral fallbacks`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(BlankCase.NORMAL, h.state.case)
        assertEquals(500.0, h.state.fallbackWeight, 1e-9)
        assertEquals(0.80, h.state.fallbackMoisture, 1e-9)
        assertEquals(40.0, h.state.fallbackDiameter, 1e-9)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `normal input resolves and echoes`() {
        val h = host()
        guard(h, 800.0, 0.80, 55.0)
        assertTrue(h.state.resolved)
        assertEquals(BlankCase.NORMAL, h.state.case)
        assertEquals(GuardReason.OK, h.state.reason)
        assertEquals(GuardMark.OK, h.lastMark)
        assertEquals(800.0, h.state.fallbackWeight, 1e-9)
        assertEquals(0.80, h.state.fallbackMoisture, 1e-9)
        assertEquals(55.0, h.state.fallbackDiameter, 1e-9)
        assertFalse(h.state.normalized)
        assertEquals(1, h.stats.normalCount)
    }

    @Test
    fun `empty fruit guarded with zero weight`() {
        val h = host()
        guard(h, 0.0, 0.80, 55.0)
        assertFalse(h.state.resolved)
        assertEquals(BlankCase.EMPTY_FRUIT, h.state.case)
        assertEquals(GuardReason.GUARDED, h.state.reason)
        assertEquals(GuardMark.GUARDED, h.lastMark)
        assertEquals(2, h.state.code)
        assertEquals(0.0, h.state.fallbackWeight, 1e-9)
        assertEquals(0.80, h.state.fallbackMoisture, 1e-9)
        assertTrue(h.state.normalized)
        assertEquals(1, h.stats.emptyFruitCount)
        assertEquals(1, h.stats.guardedCount)
    }

    @Test
    fun `zero moisture guarded to fresh reference`() {
        val h = host()
        guard(h, 800.0, 0.0, 55.0)
        assertEquals(BlankCase.ZERO_MOISTURE, h.state.case)
        assertEquals(3, h.state.code)
        assertEquals(0.80, h.state.fallbackMoisture, 1e-9)
        assertEquals(1, h.stats.zeroMoistureCount)
    }

    @Test
    fun `negative diameter guarded to zero`() {
        val h = host()
        guard(h, 800.0, 0.80, -3.0)
        assertEquals(BlankCase.NEG_DIAMETER, h.state.case)
        assertEquals(4, h.state.code)
        assertEquals(0.0, h.state.fallbackDiameter, 1e-9)
        assertEquals(1, h.stats.negDiameterCount)
    }

    @Test
    fun `all nan guarded to neutral values`() {
        val h = host()
        guard(h, Double.NaN, Double.NaN, Double.NaN)
        assertEquals(BlankCase.ALL_NAN, h.state.case)
        assertEquals(1, h.state.code)
        assertEquals(500.0, h.state.fallbackWeight, 1e-9)
        assertEquals(0.80, h.state.fallbackMoisture, 1e-9)
        assertEquals(40.0, h.state.fallbackDiameter, 1e-9)
        assertTrue(h.state.rawSnapshot.contains("nan"))
        assertEquals(1, h.stats.allNanCount)
    }

    @Test
    fun `partial nan falls to invalid but still deterministic`() {
        val h = host()
        guard(h, Double.NaN, 0.80, 55.0)
        assertEquals(GuardReason.INVALID, h.state.reason)
        assertEquals(GuardMark.INVALID, h.lastMark)
        assertEquals(7, h.state.code)
        assertTrue(h.state.fallbackWeight.isFinite())
        assertTrue(h.state.fallbackMoisture.isFinite())
        assertTrue(h.state.fallbackDiameter.isFinite())
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `oversize weight clamped to upper bound`() {
        val h = host()
        guard(h, 200000.0, 0.80, 55.0)
        assertEquals(BlankCase.OVERSIZE, h.state.case)
        assertEquals(5, h.state.code)
        assertEquals(100000.0, h.state.fallbackWeight, 1e-9)
        assertEquals(1, h.stats.oversizeCount)
    }

    @Test
    fun `三项上限闭端仍判正常回显原值`() {
        // 重量 100000.0、果径 150.0、含水率 1.0 均为上限闭端，不越界，落正常态并原样回显。
        val h = host()
        guard(h, 100000.0, 1.0, 150.0)
        assertEquals(BlankCase.NORMAL, h.state.case)
        assertEquals(100000.0, h.state.fallbackWeight, 1e-9)
        assertEquals(1.0, h.state.fallbackMoisture, 1e-9)
        assertEquals(150.0, h.state.fallbackDiameter, 1e-9)
    }

    @Test
    fun `重量果径下限闭端仍判正常不极微`() {
        // 重量 1.0、果径 1.0 为最小正值闭端，不低于下限，落正常态，不抬到下限兜底。
        val h = host()
        guard(h, 1.0, 0.80, 1.0)
        assertEquals(BlankCase.NORMAL, h.state.case)
        assertEquals(1.0, h.state.fallbackWeight, 1e-9)
        assertEquals(1.0, h.state.fallbackDiameter, 1e-9)
    }

    @Test
    fun `紧邻重量上界外判极巨钳到上限`() {
        // 100000.01 > WEIGHT_MAX=100000.0，越出闭区间，极巨并钳到上限 100000.0。
        val h = host()
        guard(h, 100000.01, 0.80, 55.0)
        assertEquals(BlankCase.OVERSIZE, h.state.case)
        assertEquals(100000.0, h.state.fallbackWeight, 1e-9)
    }

    @Test
    fun `紧邻重量下界外判极微抬到下限`() {
        // 0.99 < WEIGHT_MIN_POSITIVE=1.0，越出闭区间，极微并抬到下限 1.0。
        val h = host()
        guard(h, 0.99, 0.80, 55.0)
        assertEquals(BlankCase.UNDERSIZE, h.state.case)
        assertEquals(1.0, h.state.fallbackWeight, 1e-9)
    }

    @Test
    fun `oversize diameter clamped to upper bound`() {
        val h = host()
        guard(h, 800.0, 0.80, 200.0)
        assertEquals(BlankCase.OVERSIZE, h.state.case)
        assertEquals(150.0, h.state.fallbackDiameter, 1e-9)
    }

    @Test
    fun `oversize moisture clamped to one`() {
        val h = host()
        guard(h, 800.0, 1.20, 55.0)
        assertEquals(BlankCase.OVERSIZE, h.state.case)
        assertEquals(1.0, h.state.fallbackMoisture, 1e-9)
    }

    @Test
    fun `undersize weight raised to minimum`() {
        val h = host()
        guard(h, 0.5, 0.80, 55.0)
        assertEquals(BlankCase.UNDERSIZE, h.state.case)
        assertEquals(6, h.state.code)
        assertEquals(1.0, h.state.fallbackWeight, 1e-9)
        assertEquals(1, h.stats.undersizeCount)
    }

    @Test
    fun `undersize diameter raised to minimum`() {
        val h = host()
        guard(h, 800.0, 0.80, 0.4)
        assertEquals(BlankCase.UNDERSIZE, h.state.case)
        assertEquals(1.0, h.state.fallbackDiameter, 1e-9)
    }

    @Test
    fun `negative moisture invalid deterministic`() {
        val h = host()
        guard(h, 800.0, -0.10, 55.0)
        assertEquals(GuardReason.INVALID, h.state.reason)
        assertEquals(7, h.state.code)
        assertTrue(h.state.fallbackMoisture.isFinite())
    }

    @Test
    fun `same input twice is idempotent`() {
        val h = host()
        guard(h, 0.0, 0.80, 55.0)
        val first = h.state
        guard(h, 0.0, 0.80, 55.0)
        assertEquals(first, h.state)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `infinite input guarded as nan`() {
        val h = host()
        guard(h, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NaN)
        assertEquals(BlankCase.ALL_NAN, h.state.case)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        guard(h, 0.0, 0.80, 55.0)
        h.dispatch(GuardEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.guardedCount)
    }

    @Test
    fun `fallback fields are never null`() {
        val h = host()
        guard(h, Double.NaN, Double.NaN, Double.NaN)
        assertTrue(h.state.rawSnapshot.isNotEmpty())
        assertTrue(h.state.messageKey.isNotEmpty())
        assertTrue(h.state.adviceKey.isNotEmpty())
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        guard(h, 0.0, 0.80, 55.0)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["normalCount"])
        assertEquals(1, snap["guardedCount"])
        assertEquals(0, snap["invalidCount"])
        assertEquals(1, snap["emptyFruitCount"])
        assertEquals(0, snap["zeroMoistureCount"])
        assertEquals(0, snap["negDiameterCount"])
        assertEquals(0, snap["allNanCount"])
        assertEquals(0, snap["oversizeCount"])
        assertEquals(0, snap["undersizeCount"])
    }
}
