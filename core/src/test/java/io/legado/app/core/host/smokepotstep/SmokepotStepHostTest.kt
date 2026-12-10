package io.legado.app.core.host.smokepotstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * smokepotstep 单元测试。
 * 覆盖：五阶正常落位、边界归属（0/20/40/60/80/100）、非法入参、幂等、空态、统计口径。
 */
class SmokepotStepHostTest {

    @Test
    fun `十落一烽`() {
        assertEquals(1, SmokepotStepHost.bandOf(10.0).order)
    }

    @Test
    fun `三十落二烽`() {
        assertEquals(2, SmokepotStepHost.bandOf(30.0).order)
    }

    @Test
    fun `五十落三烽`() {
        assertEquals(3, SmokepotStepHost.bandOf(50.0).order)
    }

    @Test
    fun `七十落四烽`() {
        assertEquals(4, SmokepotStepHost.bandOf(70.0).order)
    }

    @Test
    fun `九十落五烽`() {
        assertEquals(5, SmokepotStepHost.bandOf(90.0).order)
    }

    @Test
    fun `边界二十归二烽（左闭右开）`() {
        val r = SmokepotStepHost.bandOf(20.0)
        assertEquals(2, r.order)
        assertEquals(20.0, r.lower, 1e-9)
    }

    @Test
    fun `边界四十归三烽`() {
        assertEquals(3, SmokepotStepHost.bandOf(40.0).order)
    }

    @Test
    fun `边界六十归四烽`() {
        assertEquals(4, SmokepotStepHost.bandOf(60.0).order)
    }

    @Test
    fun `边界八十归五烽`() {
        assertEquals(5, SmokepotStepHost.bandOf(80.0).order)
    }

    @Test
    fun `下界零归一烽（下闭）`() {
        val r = SmokepotStepHost.bandOf(0.0)
        assertTrue(r.valid)
        assertEquals(1, r.order)
    }

    @Test
    fun `上界一百归五烽（上闭）`() {
        val r = SmokepotStepHost.bandOf(100.0)
        assertTrue(r.valid)
        assertEquals(5, r.order)
    }

    @Test
    fun `NaN 信号落未定且不抛异常`() {
        val r = SmokepotStepHost.bandOf(Double.NaN)
        assertFalse(r.valid)
        assertEquals(0, r.order)
    }

    @Test
    fun `负信号越界`() {
        assertFalse(SmokepotStepHost.bandOf(-1.0).valid)
    }

    @Test
    fun `超一百越界`() {
        assertFalse(SmokepotStepHost.bandOf(100.5).valid)
    }

    @Test
    fun `同一信号重复落阶结果一致（幂等）`() {
        assertEquals(SmokepotStepHost.bandOf(55.0), SmokepotStepHost.bandOf(55.0))
    }

    @Test
    fun `汇总按阶号计数`() {
        val results = listOf(
            SmokepotStepHost.bandOf(10.0),
            SmokepotStepHost.bandOf(30.0),
            SmokepotStepHost.bandOf(35.0)
        )
        val summary = SmokepotStepStats.summarize(results)
        assertEquals(1, summary.counts[1])
        assertEquals(2, summary.counts[2])
        assertEquals(2, summary.dominantOrder)
    }

    @Test
    fun `阶带按阶号升序排列`() {
        val bands = SmokepotStepHost.bands()
        assertEquals(listOf(1, 2, 3, 4, 5), bands.map { it.level.order })
    }

    @Test
    fun `空批汇总返回零值不抛异常`() {
        val summary = SmokepotStepStats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0, summary.dominantOrder)
        assertEquals(0.0, SmokepotStepStats.validRate(emptyList()), 1e-9)
    }

    @Test
    fun `占比以有效条数为分母`() {
        val results = listOf(
            SmokepotStepHost.bandOf(10.0),
            SmokepotStepHost.bandOf(30.0),
            SmokepotStepHost.bandOf(-5.0)
        )
        val summary = SmokepotStepStats.summarize(results)
        assertEquals(0.5, summary.percentages[1] ?: 0.0, 1e-9)
        assertEquals(1, summary.invalidCount)
    }

    // 负向保护：distanceToRange 对 NaN/Inf 原样回调用方；主判档 bandOf 把超量程与 NaN 落未定 invalid，不抛异常。
    @Test
    fun `距离到量程对 NaN 与 Inf 原样回传现状留痕`() {
        assertTrue(SmokepotStepHost.distanceToRange(Double.NaN).isNaN())
        assertTrue(SmokepotStepHost.distanceToRange(Double.POSITIVE_INFINITY).isInfinite())
        assertFalse(SmokepotStepHost.inRange(Double.POSITIVE_INFINITY))
        assertFalse(SmokepotStepHost.inRange(Double.NaN))
        assertFalse(SmokepotStepHost.bandOf(Double.POSITIVE_INFINITY).valid)
    }
}
