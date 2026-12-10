package io.legado.app.core.host.incisecraftstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 刻纹分阶 Host 单测。
 * 覆盖：五阶落档、四档边界归属（归低阶）、非法入参、幂等、空态、边界命中标记。
 */
class IncisecraftStepHostTest {

    private val host = IncisecraftStepHost()
    private val stats = IncisecraftStepStats()

    @Test
    fun `浅刻落入开坯阶`() {
        val r = host.classify(0.10)
        assertTrue(r.isValid)
        assertEquals(1, r.stageIndex)
        assertEquals("开坯", r.stageLabel)
    }

    @Test
    fun `中等刻深落入粗刻阶`() {
        val r = host.classify(0.40)
        assertEquals(2, r.stageIndex)
    }

    @Test
    fun `较细刻深落入细刻阶`() {
        val r = host.classify(0.90)
        assertEquals(3, r.stageIndex)
    }

    @Test
    fun `深槽落入阴刻填色阶`() {
        val r = host.classify(1.60)
        assertEquals(4, r.stageIndex)
    }

    @Test
    fun `超深走刀落入打磨阶`() {
        val r = host.classify(3.00)
        assertEquals(5, r.stageIndex)
    }

    @Test
    fun `边界零点二归低阶开坯`() {
        // 口径：左开右闭，边界值归低阶，0.20 仍记开坯
        val r = host.classify(0.20)
        assertEquals(1, r.stageIndex)
        assertTrue(r.hitBoundary)
    }

    @Test
    fun `边界零点六归低阶粗刻`() {
        val r = host.classify(0.60)
        assertEquals(2, r.stageIndex)
        assertTrue(r.hitBoundary)
    }

    @Test
    fun `边界一点二归低阶细刻`() {
        val r = host.classify(1.20)
        assertEquals(3, r.stageIndex)
        assertTrue(r.hitBoundary)
    }

    @Test
    fun `边界二点零归低阶阴刻填色`() {
        val r = host.classify(2.00)
        assertEquals(4, r.stageIndex)
        assertTrue(r.hitBoundary)
    }

    @Test
    fun `零刻深归入开坯`() {
        val r = host.classify(0.0)
        assertEquals(1, r.stageIndex)
    }

    @Test
    fun `负深度判非法不抛异常`() {
        val r = host.classify(-0.5)
        assertFalse(r.isValid)
        assertEquals(IncisecraftStepCode.NEGATIVE_DEPTH, r.status)
    }

    @Test
    fun `NaN 刻深判非有限值`() {
        val r = host.classify(Double.NaN)
        assertEquals(IncisecraftStepCode.NOT_FINITE, r.status)
    }

    @Test
    fun `超上限刻深判越限`() {
        val r = host.classify(80.0)
        assertEquals(IncisecraftStepCode.OVER_LIMIT, r.status)
    }

    @Test
    fun `同刻深两次落阶一致幂等`() {
        val first = host.classify(0.90)
        val second = host.classify(0.90)
        assertEquals(first, second)
    }

    @Test
    fun `空批次汇总不抛异常`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0, summary.validCount)
        assertEquals(0.0, summary.avgDepth, 1e-9)
    }

    @Test
    fun `批量落阶保持输入次序`() {
        val results = host.classifyBatch(listOf(0.10, 1.60, 0.40))
        assertEquals(3, results.size)
        assertEquals(1, results[0].stageIndex)
        assertEquals(4, results[1].stageIndex)
        assertEquals(2, results[2].stageIndex)
    }

    @Test
    fun `非边界刻深不打命中标记`() {
        val r = host.classify(0.40)
        assertFalse(r.hitBoundary)
    }

    @Test
    fun `各阶计数补齐五档零值`() {
        val results = host.classifyBatch(listOf(0.10, 0.10, 3.00))
        val counts = stats.fullStageCounts(results)
        assertEquals(2, counts[1])
        assertEquals(0, counts[2])
        assertEquals(1, counts[5])
    }

    @Test
    fun `classifyRaw 与 classify 同阶同值`() {
        assertEquals(host.classify(0.10).stageIndex, host.classifyRaw(0.10).stageIndex)
        assertEquals(1, host.classifyRaw(0.10).stageIndex)
    }

    @Test
    fun `stageOf 有效件回档位非法件回空`() {
        assertEquals(IncisecraftStage.COARSE_CARVE, host.stageOf(0.40))
        assertEquals(null, host.stageOf(-0.5))
    }

    @Test
    fun `batchLabels 输出各档档名`() {
        assertEquals(listOf("开坯", "阴刻填色"), host.batchLabels(listOf(0.10, 1.60)))
    }

    @Test
    fun `compareDepth 按刻深前后比较`() {
        val shallow = host.classify(0.10)
        val deep = host.classify(1.60)
        assertEquals(1, host.compareDepth(deep, shallow))
        assertEquals(-1, host.compareDepth(shallow, deep))
        assertEquals(0, host.compareDepth(shallow, host.classify(0.10)))
    }

    @Test
    fun `isAdjacent 只认相邻阶号`() {
        assertTrue(host.isAdjacent(1, 2))
        assertFalse(host.isAdjacent(1, 3))
    }

    @Test
    fun `stageDepthRange 闭档与开档文本`() {
        // 区间左开右闭（Host.kt:108）：(lower, upper]，与 Model.kt:57 contains 口径一致
        assertEquals("(0.0, 0.2]", host.stageDepthRange(IncisecraftStage.ROUGH_BLANK))
        assertEquals("> 2.0", host.stageDepthRange(IncisecraftStage.POLISH))
    }

    @Test
    fun `describe 正常边界与非法件文案`() {
        assertEquals("开坯｜刻深 0.1", host.describe(host.classify(0.10)))
        assertEquals("粗刻｜刻深 0.6（边界件）", host.describe(host.classify(0.60)))
        assertEquals("刻深不能为负", host.describe(host.classify(-0.5)))
    }

    @Test
    fun `isDepthPlottable 合法区间外判不可落图`() {
        assertTrue(host.isDepthPlottable(0.10))
        assertFalse(host.isDepthPlottable(-0.5))
        assertFalse(host.isDepthPlottable(80.0))
        assertFalse(host.isDepthPlottable(Double.NaN))
    }

    @Test
    fun `边界命中清单只挑边界件`() {
        val results = host.classifyBatch(listOf(0.20, 0.40))
        assertEquals(1, stats.boundaryHitResults(results).size)
    }

    @Test
    fun `分阶平均刻深与区间`() {
        val results = host.classifyBatch(listOf(0.10, 0.18))
        assertEquals(0.14, stats.avgDepthOfStage(results, 1), 1e-9)
        assertEquals(0.10 to 0.18, stats.depthRangeOfStage(results, 1))
        assertEquals(0.0, stats.avgDepthOfStage(results, 2), 1e-9)
    }

    @Test
    fun `阶占比有效率与最深最浅下标`() {
        val results = host.classifyBatch(listOf(0.10, 3.00, -0.5))
        val ratio = stats.stageRatio(results)
        assertEquals(0.5, ratio[1]!!, 1e-9)
        assertEquals(0.5, ratio[5]!!, 1e-9)
        assertEquals(2.0 / 3.0, stats.validRatio(results), 1e-9)
        assertEquals(1, stats.deepestIndex(results))
        assertEquals(0, stats.shallowestIndex(results))
    }

    @Test
    fun `有序分布按阶号一到五排列`() {
        val results = host.classifyBatch(listOf(0.10, 3.00))
        assertEquals(listOf(1 to 1, 2 to 0, 3 to 0, 4 to 0, 5 to 1), stats.orderedDistribution(results))
    }

    @Test
    fun `infinite depth judged not finite`() {
        val r = host.classify(Double.POSITIVE_INFINITY)
        assertEquals(IncisecraftStepCode.NOT_FINITE, r.status)
    }

    @Test
    fun `upper limit depth passes as valid`() {
        val r = host.classify(IncisecraftLimits.MAX_DEPTH)
        assertTrue(r.isValid)
    }

    @Test
    fun `boundary hits counted by stage`() {
        val results = host.classifyBatch(listOf(0.20, 0.60, 0.40))
        val byStage = stats.boundaryCountByStage(results)
        assertEquals(1, byStage[1])
        assertEquals(1, byStage[2])
    }

    @Test
    fun `stage by index lookup and out of range null`() {
        assertEquals(IncisecraftStage.FINE_CARVE, IncisecraftStage.byIndex(3))
        assertEquals(null, IncisecraftStage.byIndex(99))
    }

    @Test
    fun `polish band ratio saturates to one`() {
        val r = host.classify(3.00)
        assertEquals(1.0, r.bandRatio, 1e-9)
    }
}
