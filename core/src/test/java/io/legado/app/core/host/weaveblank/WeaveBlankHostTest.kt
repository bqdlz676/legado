package io.legado.app.core.host.weaveblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * weaveblank 测试：覆盖六种残缺输入、正常透传、兜底字段、幂等与批量统计。
 */
class WeaveBlankHostTest {

    private val host = WeaveBlankHost()
    private val stats = WeaveBlankStats()

    @Test
    fun `零样本判为空采样`() {
        val out = host.inspect(0, 100.0, 50.0)
        assertEquals(BlankKind.EMPTY, out.kind)
        assertTrue(out.recovered)
    }

    @Test
    fun `负样本数同样判为空采样`() {
        val out = host.inspect(-3, 100.0, 50.0)
        assertEquals(BlankKind.EMPTY, out.kind)
    }

    @Test
    fun `单一样本判为单点`() {
        val out = host.inspect(1, 100.0, 50.0)
        assertEquals(BlankKind.SINGLE, out.kind)
    }

    @Test
    fun `零密度判为零密度`() {
        val out = host.inspect(4, 0.0, 50.0)
        assertEquals(BlankKind.ZERO_DENSITY, out.kind)
    }

    @Test
    fun `密度缺失按零密度兜底`() {
        val out = host.inspect(4, Double.NaN, 50.0)
        assertEquals(BlankKind.ZERO_DENSITY, out.kind)
    }

    @Test
    fun `张力为 NaN 判为张力缺失`() {
        val out = host.inspect(4, 100.0, Double.NaN)
        assertEquals(BlankKind.TENSION_NAN, out.kind)
    }

    @Test
    fun `密度超上限判为极密`() {
        val out = host.inspect(4, 2.0e9, 50.0)
        assertEquals(BlankKind.TOO_DENSE, out.kind)
    }

    @Test
    fun `密度低于下限判为极疏`() {
        val out = host.inspect(4, 1.0e-6, 50.0)
        assertEquals(BlankKind.TOO_SPARSE, out.kind)
    }

    @Test
    fun `正常输入透传且不标记兜底`() {
        val out = host.inspect(4, 100.0, 50.0)
        assertEquals(BlankKind.NORMAL, out.kind)
        assertFalse(out.recovered)
    }

    @Test
    fun `兜底结果带中性密度与张力`() {
        val out = host.inspect(0, Double.NaN, Double.NaN)
        assertEquals(WeaveBlankHost.FALLBACK_DENSITY, out.safeDensity, 1.0e-12)
        assertEquals(WeaveBlankHost.FALLBACK_TENSION, out.safeTension, 1.0e-12)
        assertTrue(out.message.isNotEmpty())
    }

    @Test
    fun `同一输入两次判定结果一致`() {
        val first = host.inspect(4, 100.0, Double.NaN)
        val second = host.inspect(4, 100.0, Double.NaN)
        assertEquals(first.kind, second.kind)
        assertEquals(first.safeDensity, second.safeDensity, 1.0e-12)
    }

    @Test
    fun `批量统计按类别计数`() {
        val outcomes = listOf(
            host.inspect(0, 100.0, 50.0),
            host.inspect(1, 100.0, 50.0),
            host.inspect(4, 100.0, 50.0)
        )
        val tally = stats.tally(outcomes)
        assertEquals(3, tally.total)
        assertEquals(2, tally.fallbackCount)
        assertEquals(1, tally.normalCount)
    }

    @Test
    fun `兜底占比按残缺条目计算`() {
        val outcomes = listOf(
            host.inspect(0, 100.0, 50.0),
            host.inspect(4, 100.0, 50.0)
        )
        val tally = stats.tally(outcomes)
        assertEquals(0.5, stats.fallbackRatio(tally), 1.0e-9)
    }

    @Test
    fun `最频繁残缺类别可取出`() {
        val outcomes = listOf(
            host.inspect(0, 100.0, 50.0),
            host.inspect(0, 100.0, 50.0),
            host.inspect(4, 0.0, 50.0)
        )
        val tally = stats.tally(outcomes)
        assertEquals(BlankKind.EMPTY, stats.dominantFallback(tally))
    }

    @Test
    fun `全部残缺时判定为空态底纹`() {
        val outcomes = listOf(
            host.inspect(0, 100.0, 50.0),
            host.inspect(4, 0.0, 50.0)
        )
        val tally = stats.tally(outcomes)
        assertTrue(stats.allFallback(tally))
    }

    @Test
    fun `正常但张力为负时夹到零`() {
        val out = host.inspect(4, 100.0, -20.0)
        assertEquals(BlankKind.NORMAL, out.kind)
        assertEquals(0.0, out.safeTension, 1.0e-12)
    }

    @Test
    fun `残缺结果需要兜底渲染`() {
        val out = host.inspect(1, 100.0, 50.0)
        assertTrue(host.needsFallback(out))
    }

    @Test
    fun `兜底占比过半时报告整页走空态`() {
        val outcomes = listOf(
            host.inspect(0, 100.0, 50.0),
            host.inspect(0, 100.0, 50.0),
            host.inspect(4, 100.0, 50.0)
        )
        val report = stats.report(outcomes)
        assertTrue(report.pageFallback)
        assertTrue(report.fallbackRatio >= 0.5)
    }

    @Test
    fun `严重度总分按等级权重累加`() {
        val outcomes = listOf(
            host.inspect(0, 100.0, 50.0),
            host.inspect(1, 100.0, 50.0)
        )
        val score = stats.severityScore(outcomes)
        assertTrue(score > 0)
    }

    @Test
    fun `空批 tally 全零且兜底占比归零`() {
        val tally = stats.tally(emptyList())
        assertEquals(0, tally.total)
        assertEquals(0.0, stats.fallbackRatio(tally), 1.0e-9)
    }

    @Test
    fun `正常占比与兜底占比互补`() {
        val outcomes = listOf(
            host.inspect(0, 100.0, 50.0),
            host.inspect(4, 100.0, 50.0)
        )
        val tally = stats.tally(outcomes)
        assertEquals(0.5, stats.normalRatio(tally), 1.0e-9)
        assertEquals(0.5, stats.fallbackRatio(tally), 1.0e-9)
    }

    @Test
    fun `空采样不可自愈单点可自愈`() {
        assertEquals(0, stats.recoverableCount(listOf(host.inspect(0, 100.0, 50.0))))
        assertEquals(1, stats.recoverableCount(listOf(host.inspect(1, 100.0, 50.0))))
    }

    @Test
    fun `密度归类覆盖适中极疏缺失`() {
        assertEquals("适中", host.densityBand(100.0))
        assertEquals("极疏", host.densityBand(1.0e-6))
        assertEquals("缺失", host.densityBand(Double.NaN))
    }

    @Test
    fun `样本量标签分空单点多条`() {
        assertEquals("空样本", host.sampleLabel(0))
        assertEquals("单点", host.sampleLabel(1))
        assertEquals("多条", host.sampleLabel(4))
    }

    // 负向保护：safeTension 只挡 NaN 与负值，+Inf 原样透传；主链路 NORMAL 快照带 Inf 张力，包内无除法不产 NaN。
    @Test
    fun `张力安全夹取对 Inf 原样透传现状留痕`() {
        assertEquals(WeaveBlankHost.FALLBACK_TENSION, host.safeTension(Double.NaN), 1.0e-12)
        assertEquals(0.0, host.safeTension(-1.0), 1.0e-12)
        assertTrue(host.safeTension(Double.POSITIVE_INFINITY).isInfinite())

        val out = host.inspect(4, 100.0, Double.POSITIVE_INFINITY)
        assertEquals(BlankKind.NORMAL, out.kind)
        assertFalse(out.recovered)
        assertTrue(out.safeTension.isInfinite())
    }
}
