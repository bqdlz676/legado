package io.legado.app.core.host.sampanstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// 航速包测试：覆盖五阶正常落档、边界等值归属、0/极大/NaN/Inf/负值、幂等与统计汇总。
class SampanStepHostTest {

    private val host = SampanStepHost()

    @Test
    fun `零速归入泊档`() {
        val res = host.classify(SampanStepSample(0.0)) as SampanStepResult.Success
        assertEquals(SampanStepBand.BERTH, res.value.band)
    }

    @Test
    fun `零点九九节仍归泊档`() {
        val res = host.classify(SampanStepSample(0.99)) as SampanStepResult.Success
        assertEquals(SampanStepBand.BERTH, res.value.band)
    }

    @Test
    fun `一节等值归入摇档下界含`() {
        val res = host.classify(SampanStepSample(1.0)) as SampanStepResult.Success
        assertEquals(SampanStepBand.ROCK, res.value.band)
    }

    @Test
    fun `二点九节归摇档`() {
        val res = host.classify(SampanStepSample(2.9)) as SampanStepResult.Success
        assertEquals(SampanStepBand.ROCK, res.value.band)
    }

    @Test
    fun `三节等值归入行档`() {
        val res = host.classify(SampanStepSample(3.0)) as SampanStepResult.Success
        assertEquals(SampanStepBand.ROW, res.value.band)
    }

    @Test
    fun `五点九节归行档`() {
        val res = host.classify(SampanStepSample(5.9)) as SampanStepResult.Success
        assertEquals(SampanStepBand.ROW, res.value.band)
    }

    @Test
    fun `六节等值归入驰档`() {
        val res = host.classify(SampanStepSample(6.0)) as SampanStepResult.Success
        assertEquals(SampanStepBand.FLY, res.value.band)
    }

    @Test
    fun `九点九节归驰档`() {
        val res = host.classify(SampanStepSample(9.9)) as SampanStepResult.Success
        assertEquals(SampanStepBand.FLY, res.value.band)
    }

    @Test
    fun `十节等值归入奔档`() {
        val res = host.classify(SampanStepSample(10.0)) as SampanStepResult.Success
        assertEquals(SampanStepBand.RUN, res.value.band)
    }

    @Test
    fun `极大航速归奔档且不崩溃`() {
        val res = host.classify(SampanStepSample(1.0e9)) as SampanStepResult.Success
        assertEquals(SampanStepBand.RUN, res.value.band)
    }

    @Test
    fun `航速 NaN 返回 E_NAN`() {
        val res = host.classify(SampanStepSample(Double.NaN))
        assertEquals(SampanStepError.E_NAN, (res as SampanStepResult.Failure).code)
    }

    @Test
    fun `航速无穷返回 E_INF`() {
        val res = host.classify(SampanStepSample(Double.POSITIVE_INFINITY))
        assertEquals(SampanStepError.E_INF, (res as SampanStepResult.Failure).code)
    }

    @Test
    fun `负航速返回 E_NEGATIVE`() {
        val res = host.classify(SampanStepSample(-2.0))
        assertEquals(SampanStepError.E_NEGATIVE, (res as SampanStepResult.Failure).code)
    }

    @Test
    fun `同一航速两次落档一致即幂等`() {
        val first = host.classify(SampanStepSample(4.5)) as SampanStepResult.Success
        val second = host.classify(SampanStepSample(4.5)) as SampanStepResult.Success
        assertEquals(first.value.band, second.value.band)
        assertEquals(first.value.speed, second.value.speed, 1e-12)
    }

    @Test
    fun `统计分档计数与成功失败分组`() {
        val statsHost = SampanStepStatsHost()
        val results = listOf(
            host.classify(SampanStepSample(4.5)),
            host.classify(SampanStepSample(12.0)),
            host.classify(SampanStepSample(-1.0))
        )
        val stats = statsHost.summarize(results)
        assertEquals(3, stats.total)
        assertEquals(2, stats.successCount)
        assertEquals(1, stats.failureCount)
        assertEquals(1, stats.bandCounts[SampanStepBand.ROW])
        assertEquals(1, stats.bandCounts[SampanStepBand.RUN])
    }

    @Test
    fun `空批次统计返回确定零值对象`() {
        val stats = SampanStepStatsHost().summarize(emptyList())
        assertEquals(0, stats.total)
        assertEquals(0.0, stats.avgSpeed, 1e-12)
        assertTrue(stats.bandCounts.isEmpty())
    }

    @Test
    fun `踩边界航速被标记`() {
        assertTrue(host.isAtBoundary(6.0))
        assertFalse(host.isAtBoundary(6.5))
    }

    @Test
    fun `相邻档判定成立而相隔档不相邻`() {
        assertTrue(host.areAdjacent(SampanStepBand.ROCK, SampanStepBand.ROW))
        assertFalse(host.areAdjacent(SampanStepBand.BERTH, SampanStepBand.FLY))
    }

    // 主路径：行档 4.5 节高出下界 3 节一半，富余度 0.5。
    @Test
    fun `headroom above row lower bound is half`() {
        val res = host.classify(SampanStepSample(4.5)) as SampanStepResult.Success
        assertEquals(0.5, host.headroom(res.value), 1e-12)
    }

    // 边界：行档两条 4.5、5.5 节，档内平均航速 5.0 节。
    @Test
    fun `average speed for row band reads mean`() {
        val results = listOf(
            host.classify(SampanStepSample(4.5)),
            host.classify(SampanStepSample(5.5))
        )
        assertEquals(5.0, SampanStepStatsHost().averageSpeedForBand(results, SampanStepBand.ROW), 1e-12)
    }
}
