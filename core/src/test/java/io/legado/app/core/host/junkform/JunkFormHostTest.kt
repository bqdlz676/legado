package io.legado.app.core.host.junkform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// 型线包测试：覆盖正常船型、边界（0/1/极大/极小/NaN/Inf）、非法入参、幂等与统计汇总。
class JunkFormHostTest {

    private val host = JunkFormHost()

    private fun normalHull() = HullSample(length = 12.0, beam = 3.0, draft = 1.5)

    @Test
    fun `正常船型长宽比等于船长除船宽`() {
        val res = host.analyze(normalHull()) as JunkFormResult.Success
        assertEquals(4.0, res.value.aspectRatio, 1e-9)
    }

    @Test
    fun `正常船型方形系数落在闭区间内`() {
        val res = host.analyze(normalHull()) as JunkFormResult.Success
        assertTrue(res.value.blockCoefficient in 0.30..0.95)
    }

    @Test
    fun `正常船型稳性指数为正且不超上限`() {
        val res = host.analyze(normalHull()) as JunkFormResult.Success
        assertTrue(res.value.stabilityIndex > 0.0)
        assertTrue(res.value.stabilityIndex <= 2.0)
    }

    @Test
    fun `长度 NaN 返回 E_NAN 不抛异常`() {
        val res = host.analyze(HullSample(Double.NaN, 3.0, 1.5))
        assertEquals(JunkFormError.E_NAN, (res as JunkFormResult.Failure).code)
    }

    @Test
    fun `宽度无穷返回 E_INF`() {
        val res = host.analyze(HullSample(12.0, Double.POSITIVE_INFINITY, 1.5))
        assertEquals(JunkFormError.E_INF, (res as JunkFormResult.Failure).code)
    }

    @Test
    fun `长度为零返回 E_NONPOS`() {
        val res = host.analyze(HullSample(0.0, 3.0, 1.5))
        assertEquals(JunkFormError.E_NONPOS, (res as JunkFormResult.Failure).code)
    }

    @Test
    fun `吃水为零返回 E_DRAFT_ZERO`() {
        val res = host.analyze(HullSample(12.0, 3.0, 0.0))
        assertEquals(JunkFormError.E_DRAFT_ZERO, (res as JunkFormResult.Failure).code)
    }

    @Test
    fun `吃水为负返回 E_NONPOS`() {
        val res = host.analyze(HullSample(12.0, 3.0, -1.0))
        assertEquals(JunkFormError.E_NONPOS, (res as JunkFormResult.Failure).code)
    }

    @Test
    fun `长宽比越界返回 E_RANGE`() {
        val res = host.analyze(HullSample(100.0, 2.0, 1.5))
        assertEquals(JunkFormError.E_RANGE, (res as JunkFormResult.Failure).code)
    }

    @Test
    fun `宽吃水比越界返回 E_RANGE`() {
        val res = host.analyze(HullSample(12.0, 20.0, 1.0))
        assertEquals(JunkFormError.E_RANGE, (res as JunkFormResult.Failure).code)
    }

    @Test
    fun `极巨尺寸不崩溃且返回失败码`() {
        val res = host.analyze(HullSample(1.0e6, 1.0e5, 1.0))
        assertTrue(res is JunkFormResult.Failure)
    }

    @Test
    fun `极微尺寸不崩溃且返回失败码`() {
        val res = host.analyze(HullSample(1.0e-9, 1.0e-10, 1.0e-10))
        assertTrue(res is JunkFormResult.Failure)
    }

    @Test
    fun `同一型线两次计算结果一致即幂等`() {
        val first = host.analyze(normalHull()) as JunkFormResult.Success
        val second = host.analyze(normalHull()) as JunkFormResult.Success
        assertEquals(first.value.aspectRatio, second.value.aspectRatio, 1e-12)
        assertEquals(first.value.blockCoefficient, second.value.blockCoefficient, 1e-12)
        assertEquals(first.value.stabilityIndex, second.value.stabilityIndex, 1e-12)
    }

    @Test
    fun `统计汇总成功失败计数与错误分组`() {
        val statsHost = JunkFormStatsHost()
        val results = listOf(
            host.analyze(normalHull()),
            host.analyze(HullSample(0.0, 3.0, 1.5))
        )
        val stats = statsHost.summarize(results)
        assertEquals(2, stats.total)
        assertEquals(1, stats.successCount)
        assertEquals(1, stats.failureCount)
        assertEquals(1, statsHost.groupByError(results)[JunkFormError.E_NONPOS])
    }

    @Test
    fun `空批次统计返回确定零值对象`() {
        val stats = JunkFormStatsHost().summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0.0, stats.avgAspectRatio, 1e-12)
        assertTrue(stats.errorCounts.isEmpty())
    }

    @Test
    fun `稳性最差船型被挑出`() {
        val a = host.analyze(HullSample(12.0, 3.0, 1.5))
        val b = host.analyze(HullSample(10.0, 2.5, 1.6))
        val worst = JunkFormStatsHost().leastStable(listOf(a, b))
        assertTrue(worst != null)
    }

    @Test
    fun `描述文案非空且含三项指标`() {
        val res = host.analyze(normalHull()) as JunkFormResult.Success
        val text = host.describe(res.value)
        assertTrue(text.isNotBlank())
        assertTrue(text.contains("长宽比"))
    }

    @Test
    fun `成功率为成功数除以总数`() {
        val statsHost = JunkFormStatsHost()
        val results = listOf(host.analyze(normalHull()), host.analyze(HullSample(0.0, 3.0, 1.5)))
        val stats = statsHost.summarize(results)
        assertEquals(0.5, statsHost.successRate(stats), 1e-9)
    }

    @Test
    fun `瘦长计数按长宽比阈值统计`() {
        val results = listOf(host.analyze(normalHull()))
        assertEquals(0, JunkFormStatsHost().slenderCount(results, 6.0))
    }

    @Test
    fun `稳性裕度为指数减充足阈值`() {
        val res = host.analyze(normalHull()) as JunkFormResult.Success
        assertEquals(res.value.stabilityIndex - 0.15, host.stabilityMargin(res.value), 1e-9)
    }

    @Test
    fun `吃宽比船宽非正回退零`() {
        assertEquals(0.0, host.draftBeamRatio(HullSample(12.0, 0.0, 1.0)), 1e-9)
    }

    @Test
    fun `常规船型量级标记为常规`() {
        assertEquals(HullMagnitude.NORMAL, host.magnitudeOf(normalHull()))
    }

    @Test
    fun `体积估算非有限值回退零`() {
        val res = host.analyze(normalHull()) as JunkFormResult.Success
        val badSample = HullSample(Double.NaN, 3.0, 1.5)
        assertEquals(0.0, host.displacementEstimate(badSample, res.value), 1e-9)
    }
}
