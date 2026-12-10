package io.legado.app.core.host.inkingstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 刷印阶段测试：覆盖五阶落阶、四档边界等值归属、非法入参、幂等与空态统计。
 * 边界口径：下界含、上界不含，恰在边界归高阶。
 */
class InkingStepHostTest {

    private val host = InkingStepHost

    @Test
    fun `干墨施压不足 归入上墨阶`() {
        val result = host.classify(5.0, 50.0)
        assertEquals(PrintStage.INKING, result.stage)
        assertEquals(InkTier.DRY, result.inkTier)
    }

    @Test
    fun `匀墨轻压 落入覆纸阶`() {
        val result = host.classify(50.0, 10.0)
        assertEquals(PrintStage.COVERING, result.stage)
        assertEquals(InkTier.EVEN, result.inkTier)
        assertEquals(PressureTier.LIGHT, result.pressureTier)
    }

    @Test
    fun `匀墨匀压 落入刷印阶`() {
        val result = host.classify(50.0, 30.0)
        assertEquals(PrintStage.BRUSHING, result.stage)
        assertEquals(PressureTier.MEDIUM, result.pressureTier)
    }

    @Test
    fun `饱墨轻压 落入揭纸阶`() {
        val result = host.classify(80.0, 20.0)
        assertEquals(PrintStage.PEELING, result.stage)
        assertEquals(InkTier.RICH, result.inkTier)
    }

    @Test
    fun `近零压干墨 落入晾干阶`() {
        val result = host.classify(5.0, 5.0)
        assertEquals(PrintStage.DRYING, result.stage)
    }

    @Test
    fun `墨量边界 20 归高阶薄墨档`() {
        val result = host.classify(20.0, 30.0)
        assertEquals(InkTier.THIN, result.inkTier)
    }

    @Test
    fun `墨量边界 40 归高阶匀墨档`() {
        val result = host.classify(40.0, 30.0)
        assertEquals(InkTier.EVEN, result.inkTier)
    }

    @Test
    fun `墨量边界 70 归高阶饱墨档`() {
        val result = host.classify(70.0, 30.0)
        assertEquals(InkTier.RICH, result.inkTier)
    }

    @Test
    fun `压力边界 25 归高阶匀压档`() {
        val result = host.classify(50.0, 25.0)
        assertEquals(PressureTier.MEDIUM, result.pressureTier)
    }

    @Test
    fun `压力边界 50 归高阶重压档`() {
        val result = host.classify(50.0, 50.0)
        assertEquals(PressureTier.HEAVY, result.pressureTier)
    }

    @Test
    fun `压力边界 75 归高阶极重压档`() {
        val result = host.classify(50.0, 75.0)
        assertEquals(PressureTier.EXTREME, result.pressureTier)
    }

    @Test
    fun `NaN 墨量返回错误码不抛异常`() {
        val result = host.classify(Double.NaN, 30.0)
        assertFalse(result.errorCode == InkingStepCode.OK)
        assertEquals(InkingStepCode.BAD_INK, result.errorCode)
    }

    @Test
    fun `负压力返回错误码不抛异常`() {
        val result = host.classify(50.0, -5.0)
        assertEquals(InkingStepCode.BAD_PRESSURE, result.errorCode)
    }

    @Test
    fun `极大墨量读数不崩溃归饱墨`() {
        val result = host.classify(150.0, 80.0)
        assertEquals(InkTier.RICH, result.inkTier)
        assertEquals(PrintStage.BRUSHING, result.stage)
    }

    @Test
    fun `同一样本两次落阶幂等一致`() {
        val first = host.classify(50.0, 30.0)
        val second = host.classify(50.0, 30.0)
        assertEquals(first, second)
    }

    @Test
    fun `空列表统计返回 Empty 口径`() {
        val stats = InkingStepStats.summarize(emptyList())
        assertEquals(InkingStepStats.Empty, stats)
        assertEquals("", stats.dominantStage)
    }

    @Test
    fun `统计工序分布与主工序正确`() {
        val results = host.classifyAll(
            listOf(
                InkingStepSample(50.0, 30.0),
                InkingStepSample(80.0, 20.0),
                InkingStepSample(50.0, 30.0),
                InkingStepSample(Double.NaN, 1.0)
            )
        )
        val stats = InkingStepStats.summarize(results)
        assertEquals(4, stats.total)
        assertEquals(3, stats.validCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(2, stats.stageBreakdown[PrintStage.BRUSHING.label])
        assertEquals(PrintStage.BRUSHING.label, stats.dominantStage)
        assertTrue(stats.dominantRatio > 0.6)
    }

    @Test
    fun `非法结果枚举兜底非 null`() {
        val result = host.classify(-1.0, Double.POSITIVE_INFINITY)
        assertEquals(PrintStage.INKING, result.stage)
        assertEquals(InkTier.DRY, result.inkTier)
    }

    @Test
    fun `相邻工序差一为相邻跨阶不相邻`() {
        assertTrue(host.adjacent(PrintStage.BRUSHING, PrintStage.PEELING))
        assertFalse(host.adjacent(PrintStage.INKING, PrintStage.BRUSHING))
    }

    @Test
    fun `trace 记录相邻与工序递增`() {
        val transitions = host.trace(
            listOf(InkingStepSample(50.0, 30.0), InkingStepSample(80.0, 20.0))
        )
        assertEquals(1, transitions.size)
        assertTrue(transitions[0].adjacent)
        assertTrue(transitions[0].ordered)
    }

    @Test
    fun `boundaryReport 回源两侧边界常量`() {
        val report = host.boundaryReport()
        assertTrue(report.contains("20/40/70"))
        assertTrue(report.contains("25/50/75"))
    }

    @Test
    fun `orderedStages 按工序号升序`() {
        assertEquals(listOf(1, 2, 3, 4, 5), host.orderedStages().map { it.code })
    }

    @Test
    fun `needsBrushwork 墨足且施压才成立`() {
        assertTrue(host.needsBrushwork(50.0, 30.0))
        assertFalse(host.needsBrushwork(5.0, 5.0))
    }

    @Test
    fun `transitionReport 汇总跳阶与倒序条数`() {
        val transitions = host.trace(
            listOf(InkingStepSample(50.0, 30.0), InkingStepSample(80.0, 20.0))
        )
        assertEquals("衔接 1 段，跳阶 0 段，倒序 0 段", host.transitionReport(transitions))
    }

    @Test
    fun `非法 reason 回源墨量与压力字段`() {
        val badInk = host.classify(Double.NaN, 30.0)
        assertTrue(badInk.reason.contains("墨量"))
        val badPressure = host.classify(50.0, Double.POSITIVE_INFINITY)
        assertTrue(badPressure.reason.contains("压力"))
    }
}
