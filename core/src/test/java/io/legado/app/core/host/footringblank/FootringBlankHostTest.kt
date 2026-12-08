package io.legado.app.core.host.footringblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底测试（footringblank）。
 * 覆盖六类坏输入的确定出参、标签归属、分流顺序、空态、幂等与汇总计数。
 */
class FootringBlankHostTest {

    @Test
    fun `空盆身归入 EMPTY_BODY 且三向归零`() {
        val out = FootringBlankHost.guard(FootringBlankInput.empty())
        assertEquals(BlankReason.EMPTY_BODY, out.reason)
        assertEquals(0.0, out.clampedMouth, 1e-12)
        assertFalse(out.recoverable)
    }

    @Test
    fun `零口径归入 ZERO_MOUTH 并夹到下限`() {
        val out = FootringBlankHost.guard(FootringBlankInput(0.0, 12.0, 15.0, false))
        assertEquals(BlankReason.ZERO_MOUTH, out.reason)
        assertEquals(FootringBlankHost.MIN_DIM, out.clampedMouth, 1e-12)
    }

    @Test
    fun `负底径归入 NEGATIVE_BASE 并夹零`() {
        val out = FootringBlankHost.guard(FootringBlankInput(20.0, -3.0, 15.0, false))
        assertEquals(BlankReason.NEGATIVE_BASE, out.reason)
        assertEquals(0.0, out.clampedBase, 1e-12)
    }

    @Test
    fun `全 NaN 归入 ALL_NAN`() {
        val out = FootringBlankHost.guard(
            FootringBlankInput(Double.NaN, Double.NaN, Double.NaN, false)
        )
        assertEquals(BlankReason.ALL_NAN, out.reason)
        assertFalse(out.recoverable)
    }

    @Test
    fun `超上限归入 OVERSIZE 并夹到上限`() {
        val out = FootringBlankHost.guard(FootringBlankInput(1200.0, 12.0, 15.0, false))
        assertEquals(BlankReason.OVERSIZE, out.reason)
        assertEquals(FootringBlankHost.MAX_DIM, out.clampedMouth, 1e-12)
    }

    @Test
    fun `低于下限归入 UNDERSIZE 并夹到下限`() {
        val out = FootringBlankHost.guard(FootringBlankInput(0.5, 12.0, 15.0, false))
        assertEquals(BlankReason.UNDERSIZE, out.reason)
        assertEquals(FootringBlankHost.MIN_DIM, out.clampedMouth, 1e-12)
    }

    @Test
    fun `正常样透传为 OK`() {
        val out = FootringBlankHost.guard(FootringBlankInput(20.0, 12.0, 15.0, false))
        assertEquals(BlankReason.OK, out.reason)
        assertTrue(out.recoverable)
    }

    @Test
    fun `兜底出参字段永不为 null`() {
        val out = FootringBlankHost.guard(FootringBlankInput.empty())
        assertNotNull(out.note)
        assertNotNull(out.reason)
    }

    @Test
    fun `批量兜底逐条出参不抛异常`() {
        val outs = FootringBlankHost.guardAll(
            listOf(
                FootringBlankInput(20.0, 12.0, 15.0, false),
                FootringBlankInput(0.0, 0.0, 0.0, false),
                FootringBlankInput(Double.NaN, Double.NaN, Double.NaN, false)
            )
        )
        assertEquals(3, outs.size)
    }

    @Test
    fun `空批次汇总各项归零`() {
        val stats = FootringBlankStatsKeeper.summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0, stats.fallback)
        assertEquals(0.0, stats.fallbackRate, 1e-12)
    }

    @Test
    fun `混合批次正常与兜底分流计数正确`() {
        val outs = FootringBlankHost.guardAll(
            listOf(
                FootringBlankInput(20.0, 12.0, 15.0, false),
                FootringBlankInput(0.0, 12.0, 15.0, false),
                FootringBlankInput(20.0, -3.0, 15.0, false)
            )
        )
        val stats = FootringBlankStatsKeeper.summarize(outs)
        assertEquals(3, stats.total)
        assertEquals(1, stats.normal)
        assertEquals(2, stats.fallback)
        assertEquals(2.0 / 3.0, stats.fallbackRate, 1e-12)
    }

    @Test
    fun `未命中原因标签计数为零`() {
        val stats = FootringBlankStatsKeeper.summarize(emptyList())
        assertEquals(0, FootringBlankStatsKeeper.countReason(stats, BlankReason.OVERSIZE))
    }

    @Test
    fun `同一输入两次兜底结论一致即幂等`() {
        val input = FootringBlankInput(0.5, 12.0, 15.0, false)
        val a = FootringBlankHost.guard(input)
        val b = FootringBlankHost.guard(input)
        assertEquals(a.reason, b.reason)
        assertEquals(a.clampedMouth, b.clampedMouth, 1e-12)
    }

    @Test
    fun `空身标记优先于全 NaN 判定`() {
        val out = FootringBlankHost.guard(
            FootringBlankInput(Double.NaN, Double.NaN, Double.NaN, true)
        )
        assertEquals(BlankReason.EMPTY_BODY, out.reason)
    }

    @Test
    fun `零口径优先于负底径判定`() {
        val out = FootringBlankHost.guard(FootringBlankInput(0.0, -2.0, 15.0, false))
        assertEquals(BlankReason.ZERO_MOUTH, out.reason)
    }

    @Test
    fun `极巨优先于极微判定`() {
        val out = FootringBlankHost.guard(FootringBlankInput(1200.0, 0.4, 15.0, false))
        assertEquals(BlankReason.OVERSIZE, out.reason)
    }

    @Test
    fun `各原因标签计数可分别取出`() {
        val outs = FootringBlankHost.guardAll(
            listOf(
                FootringBlankInput(0.0, 12.0, 15.0, false),
                FootringBlankInput(0.0, 12.0, 15.0, false),
                FootringBlankInput(20.0, -3.0, 15.0, false)
            )
        )
        val stats = FootringBlankStatsKeeper.summarize(outs)
        assertEquals(2, FootringBlankStatsKeeper.countReason(stats, BlankReason.ZERO_MOUTH))
        assertEquals(1, FootringBlankStatsKeeper.countReason(stats, BlankReason.NEGATIVE_BASE))
    }

    @Test
    fun `兜底出参夹取值有限可继续参与计算`() {
        val out = FootringBlankHost.guard(FootringBlankInput(5000.0, -9.0, 0.2, false))
        assertTrue(out.clampedMouth.isFinite())
        assertTrue(out.clampedBase.isFinite())
        assertTrue(out.clampedHeight.isFinite())
    }

    @Test
    fun `工艺边界含等号合法透传非有限值归零`() {
        val min = FootringBlankHost.guard(FootringBlankInput(1.0, 1.0, 1.0, false))
        assertEquals(BlankReason.OK, min.reason)
        val max = FootringBlankHost.guard(FootringBlankInput(1000.0, 1000.0, 1000.0, false))
        assertEquals(BlankReason.OK, max.reason)

        assertEquals(0.0, FootringBlankHost.safeMouth(Double.NaN), 1e-12)
        assertEquals(0.0, FootringBlankHost.safeMouth(Double.POSITIVE_INFINITY), 1e-12)
        assertEquals(0.0, FootringBlankHost.safeBase(Double.NEGATIVE_INFINITY), 1e-12)
    }

    @Test
    fun `混合批次软硬兜底可修复与健康率复算`() {
        val outs = FootringBlankHost.guardAll(
            listOf(
                FootringBlankInput(20.0, 12.0, 15.0, false),
                FootringBlankInput(0.0, 12.0, 15.0, false),
                FootringBlankInput.empty(),
                FootringBlankInput(1200.0, 12.0, 15.0, false),
                FootringBlankInput(0.5, 12.0, 15.0, false)
            )
        )
        val stats = FootringBlankStatsKeeper.summarize(outs)
        assertEquals(5, stats.total)
        assertEquals(1, stats.normal)
        assertEquals(4, stats.fallback)
        assertEquals(0.8, stats.fallbackRate, 1e-12)
        assertEquals(1, FootringBlankStatsKeeper.hardFallbackCount(outs))
        assertEquals(4, FootringBlankStatsKeeper.recoverableCount(outs))
        assertEquals(0.2, FootringBlankStatsKeeper.healthyRate(stats), 1e-12)
        assertNotNull(FootringBlankStatsKeeper.mostFrequentReason(outs))
    }
}
