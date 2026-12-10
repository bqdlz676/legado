package io.legado.app.core.host.teacupblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空规格兜底纯 JVM 单测：六种异常输入各落确定归因，安全值有限非 null，
 * 覆盖优先级、归一规则、幂等、空态统计。
 */
class TeacupblankHostTest {

    private fun host() = TeacupblankHost()

    private fun blank(d: Double, h: Double, tea: Double) = BlankInput(d, h, tea)

    @Test
    fun `all zero maps to empty spec`() {
        val r = host().sanitize(blank(0.0, 0.0, 0.0))
        assertEquals(BlankReason.EMPTY_SPEC, r.reason)
        assertTrue(r.handled)
    }

    @Test
    fun `zero tea maps to zero tea`() {
        val r = host().sanitize(blank(357.0, 35.0, 0.0))
        assertEquals(BlankReason.ZERO_TEA, r.reason)
    }

    @Test
    fun `negative thickness maps to negative thickness`() {
        val r = host().sanitize(blank(357.0, -3.0, 7.0))
        assertEquals(BlankReason.NEGATIVE_THICKNESS, r.reason)
    }

    @Test
    fun `all nan maps to all nan`() {
        val r = host().sanitize(blank(Double.NaN, Double.NaN, Double.NaN))
        assertEquals(BlankReason.ALL_NAN, r.reason)
    }

    @Test
    fun `huge value maps to extreme huge`() {
        val r = host().sanitize(blank(2.0e9, 35.0, 7.0))
        assertEquals(BlankReason.EXTREME_HUGE, r.reason)
    }

    @Test
    fun `tiny value maps to extreme tiny`() {
        val r = host().sanitize(blank(1.0e-12, 35.0, 7.0))
        assertEquals(BlankReason.EXTREME_TINY, r.reason)
    }

    @Test
    fun `valid spec maps to ok`() {
        val r = host().sanitize(blank(357.0, 35.0, 7.0))
        assertEquals(BlankReason.OK, r.reason)
    }

    @Test
    fun `safe values are finite after fallback`() {
        val r = host().sanitize(blank(Double.NaN, -3.0, 2.0e9))
        assertFalse(r.diameterSafe.isNaN())
        assertFalse(r.thicknessSafe.isNaN())
        assertFalse(r.teaSafe.isNaN())
    }

    @Test
    fun `nan normalizes to zero safe value`() {
        val r = host().sanitize(blank(Double.NaN, 35.0, 7.0))
        assertEquals(0.0, r.diameterSafe, 1e-9)
    }

    @Test
    fun `huge diameter clamps to sane max`() {
        val r = host().sanitize(blank(2.0e9, 35.0, 7.0))
        assertEquals(BlankBounds.DIAMETER_SANE_MAX, r.diameterSafe, 1e-9)
    }

    @Test
    fun `sanitize is idempotent`() {
        val h = host()
        val a = h.sanitize(blank(357.0, 35.0, 7.0))
        val b = h.sanitize(blank(357.0, 35.0, 7.0))
        assertEquals(a.reason, b.reason)
        assertEquals(a.diameterSafe, b.diameterSafe, 1e-9)
        assertEquals(a.teaSafe, b.teaSafe, 1e-9)
    }

    @Test
    fun `stats tally reasons and ok count`() {
        val stats = TeacupblankStats()
        val h = host()
        stats.record(h.sanitize(blank(357.0, 35.0, 7.0)))
        stats.record(h.sanitize(blank(0.0, 0.0, 0.0)))
        stats.record(h.sanitize(blank(357.0, -3.0, 7.0)))
        assertEquals(3, stats.eventTotal)
        assertEquals(1, stats.okCount)
        assertEquals(2, stats.invalidCount())
        assertEquals(1, stats.countOf(BlankReason.EMPTY_SPEC))
        assertEquals(1, stats.countOf(BlankReason.NEGATIVE_THICKNESS))
    }

    @Test
    fun `every fallback case is handled`() {
        val stats = TeacupblankStats()
        val h = host()
        stats.record(h.sanitize(blank(0.0, 0.0, 0.0)))
        stats.record(h.sanitize(blank(357.0, 35.0, 0.0)))
        stats.record(h.sanitize(blank(357.0, -3.0, 7.0)))
        stats.record(h.sanitize(blank(Double.NaN, Double.NaN, Double.NaN)))
        stats.record(h.sanitize(blank(2.0e9, 35.0, 7.0)))
        stats.record(h.sanitize(blank(1.0e-12, 35.0, 7.0)))
        assertTrue(stats.allHandled())
    }

    @Test
    fun `all nan wins over empty spec priority`() {
        val r = host().sanitize(blank(Double.NaN, Double.NaN, Double.NaN))
        assertFalse(r.reason == BlankReason.EMPTY_SPEC)
        assertEquals(BlankReason.ALL_NAN, r.reason)
    }

    @Test
    fun `tiny tea maps to extreme tiny`() {
        val r = host().sanitize(blank(357.0, 35.0, 1.0e-13))
        assertEquals(BlankReason.EXTREME_TINY, r.reason)
    }

    @Test
    fun `negative thickness safe value falls back zero`() {
        val r = host().sanitize(blank(357.0, -3.0, 7.0))
        assertEquals(0.0, r.thicknessSafe, 1e-9)
    }

    @Test
    fun `empty stats report zero ratio and no records`() {
        val stats = TeacupblankStats()
        assertEquals(0.0, stats.okRatio(), 1e-9)
        assertTrue(stats.allHandled())
        assertFalse(stats.hasRecords())
    }
}
