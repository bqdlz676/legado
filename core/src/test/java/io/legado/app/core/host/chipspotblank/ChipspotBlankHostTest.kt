package io.legado.app.core.host.chipspotblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 镇纸兜底纯 JVM 单测：六种异常输入各返确定对象，断言均为具体值——改坏行为即变红。
 * 覆盖空态、零面积、负高度、全 NaN、极巨、极微、正常、幂等、空态初值、统计计数。
 */
class ChipspotBlankHostTest {

    private fun host() = ChipspotBlankHost()

    @Test
    fun `all zero falls to empty paperweight`() {
        val r = host().evaluate(0.0, 0.0, 0.0)
        assertEquals(ChipspotBlankReason.EMPTY, r.reason)
        assertTrue(r.recovered)
        assertEquals(ChipspotBlankBounds.MIN_AREA_MM2, r.areaMm2, 1e-9)
        assertEquals(ChipspotBlankBounds.MIN_HEIGHT_MM, r.heightMm, 1e-9)
        assertEquals(ChipspotBlankBounds.MIN_DENSITY, r.density, 1e-9)
    }

    @Test
    fun `zero area falls to zero area`() {
        val r = host().evaluate(0.0, 30.0, 2.6)
        assertEquals(ChipspotBlankReason.ZERO_AREA, r.reason)
        assertTrue(r.recovered)
        assertEquals(30.0, r.heightMm, 1e-9)
    }

    @Test
    fun `negative height falls to negative height`() {
        val r = host().evaluate(1000.0, -5.0, 2.6)
        assertEquals(ChipspotBlankReason.NEGATIVE_HEIGHT, r.reason)
        assertEquals(ChipspotBlankBounds.MIN_HEIGHT_MM, r.heightMm, 1e-9)
    }

    @Test
    fun `all nan falls to all nan`() {
        val r = host().evaluate(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(ChipspotBlankReason.ALL_NAN, r.reason)
        assertTrue(r.recovered)
        assertEquals(ChipspotBlankBounds.MIN_AREA_MM2, r.areaMm2, 1e-9)
    }

    @Test
    fun `mixed nan still closes as all nan`() {
        val r = host().evaluate(Double.NaN, 30.0, 2.6)
        assertEquals(ChipspotBlankReason.ALL_NAN, r.reason)
    }

    @Test
    fun `oversize area height density clamps to upper bound`() {
        val r = host().evaluate(30000.0, 130.0, 4.0)
        assertEquals(ChipspotBlankReason.OVERSIZE, r.reason)
        assertEquals(ChipspotBlankBounds.MAX_AREA_MM2, r.areaMm2, 1e-9)
        assertEquals(ChipspotBlankBounds.MAX_HEIGHT_MM, r.heightMm, 1e-9)
        assertEquals(ChipspotBlankBounds.MAX_DENSITY, r.density, 1e-9)
    }

    @Test
    fun `undersize area clamps to lower bound`() {
        val r = host().evaluate(100.0, 30.0, 2.6)
        assertEquals(ChipspotBlankReason.UNDERSIZE, r.reason)
        assertEquals(ChipspotBlankBounds.MIN_AREA_MM2, r.areaMm2, 1e-9)
    }

    @Test
    fun `undersize density below minimum`() {
        val r = host().evaluate(1000.0, 30.0, 1.0)
        assertEquals(ChipspotBlankReason.UNDERSIZE, r.reason)
        assertEquals(ChipspotBlankBounds.MIN_DENSITY, r.density, 1e-9)
    }

    @Test
    fun `oversize density above maximum`() {
        val r = host().evaluate(1000.0, 30.0, 4.0)
        assertEquals(ChipspotBlankReason.OVERSIZE, r.reason)
    }

    @Test
    fun `oversize height above maximum`() {
        val r = host().evaluate(1000.0, 130.0, 2.6)
        assertEquals(ChipspotBlankReason.OVERSIZE, r.reason)
    }

    @Test
    fun `normal input stays ready without recovery`() {
        val r = host().evaluate(1000.0, 30.0, 2.6)
        assertEquals(ChipspotBlankReason.READY, r.reason)
        assertFalse(r.recovered)
        assertEquals(1000.0, r.areaMm2, 1e-9)
    }

    @Test
    fun `repeated evaluate is idempotent`() {
        val h = host()
        val first = h.evaluate(100.0, 3.0, 1.0)
        val second = h.evaluate(100.0, 3.0, 1.0)
        assertEquals(first, second)
        assertEquals(2, h.stats().eventTotal)
    }

    @Test
    fun `fresh host starts from empty state and zero stats`() {
        val h = host()
        assertFalse(h.state.recovered)
        assertEquals(ChipspotBlankStats.Empty, h.stats())
    }

    @Test
    fun `stats record six fallback scenarios`() {
        val h = host()
        h.evaluate(0.0, 0.0, 0.0)
        h.evaluate(0.0, 30.0, 2.6)
        h.evaluate(1000.0, -5.0, 2.6)
        h.evaluate(Double.NaN, Double.NaN, Double.NaN)
        h.evaluate(30000.0, 130.0, 4.0)
        h.evaluate(100.0, 30.0, 2.6)
        val s = h.stats()
        assertEquals(6, s.eventTotal)
        assertEquals(1, s.emptyCount)
        assertEquals(1, s.zeroAreaCount)
        assertEquals(1, s.negativeHeightCount)
        assertEquals(1, s.allNanCount)
        assertEquals(1, s.oversizeCount)
        assertEquals(1, s.undersizeCount)
    }

    @Test
    fun `ready input increments ready count`() {
        val h = host()
        h.evaluate(1000.0, 30.0, 2.6)
        assertEquals(1, h.stats().readyCount)
    }

    @Test
    fun `oversize is fatal while zero area is mid severity`() {
        val over = host().evaluate(30000.0, 130.0, 4.0)
        assertTrue(over.fatal)
        val zero = host().evaluate(0.0, 30.0, 2.6)
        assertFalse(zero.fatal)
        assertEquals(ChipspotSeverity.MID, zero.severity)
    }

    @Test
    fun `recovered count counts bad fields`() {
        val r = host().evaluate(100.0, 3.0, 1.0)
        assertEquals(3, r.recoveredCount)
    }

    @Test
    fun `fallback ratio mixed and empty fallback`() {
        val h = host()
        h.evaluate(1000.0, 30.0, 2.6)
        h.evaluate(30000.0, 130.0, 4.0)
        assertEquals(0.5, h.stats().fallbackRatio(), 1e-9)
        assertEquals(0.0, ChipspotBlankStats.Empty.fallbackRatio(), 1e-9)
    }

    @Test
    fun `fatal ratio and average recovered fields`() {
        val h = host()
        h.evaluate(30000.0, 130.0, 4.0)
        assertEquals(1.0, h.stats().fatalRatio(), 1e-9)
        h.evaluate(100.0, 3.0, 1.0)
        assertEquals(3.0, h.stats().averageRecoveredFields(), 1e-9)
    }

    @Test
    fun `severity mapping ready low negative mid empty high`() {
        assertEquals(ChipspotSeverity.LOW, host().evaluate(1000.0, 30.0, 2.6).severity)
        assertEquals(ChipspotSeverity.MID, host().evaluate(1000.0, -5.0, 2.6).severity)
        assertEquals(ChipspotSeverity.HIGH, host().evaluate(0.0, 0.0, 0.0).severity)
    }

    @Test
    fun `model helpers nan zero bounds and clamp nan`() {
        assertTrue(ChipspotBlankModel.hasNaN(Double.NaN, 30.0, 2.6))
        assertTrue(ChipspotBlankModel.allZero(0.0, 0.0, 0.0))
        assertTrue(ChipspotBlankModel.inBounds(1000.0, 30.0, 2.6))
        assertFalse(ChipspotBlankModel.inBounds(100.0, 30.0, 2.6))
        assertEquals(200.0, ChipspotBlankModel.clamp(Double.NaN, 200.0, 20000.0), 1e-9)
    }

    @Test
    fun `snapshot exposes counters and fatal tally`() {
        val h = host()
        h.evaluate(30000.0, 130.0, 4.0)
        val snap = h.stats().snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["fatalCount"])
        assertTrue(snap.containsKey("recoveredFieldTotal"))
    }

    @Test
    fun `range boundaries equality stay ready`() {
        val lower = host().evaluate(200.0, 8.0, 1.8)
        assertEquals(ChipspotBlankReason.READY, lower.reason)
        val upper = host().evaluate(20000.0, 120.0, 3.2)
        assertEquals(ChipspotBlankReason.READY, upper.reason)
    }

    @Test
    fun `clamp upper lower and nan fall back to bounds`() {
        assertEquals(20000.0, ChipspotBlankModel.clamp(30000.0, 200.0, 20000.0), 1e-9)
        assertEquals(200.0, ChipspotBlankModel.clamp(100.0, 200.0, 20000.0), 1e-9)
    }

    @Test
    fun `clampCount zero when in bounds three when all bad`() {
        assertEquals(0, ChipspotBlankModel.clampCount(1000.0, 30.0, 2.6))
        assertEquals(3, ChipspotBlankModel.clampCount(100.0, 3.0, 1.0))
    }

    @Test
    fun `fatal flag separates high severity from mid`() {
        assertTrue(ChipspotBlankModel.isFatal(ChipspotBlankReason.OVERSIZE))
        assertFalse(ChipspotBlankModel.isFatal(ChipspotBlankReason.ZERO_AREA))
    }
}
