package io.legado.app.core.host.glazewashstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 施釉分阶宿主单测：覆盖五阶落定、四档边界等值归属、边界标注、非法入参、幂等与空态。
 */
class GlazeWashStepHostTest {

    @Test
    fun `练泥阶归入最早期`() {
        val r = GlazeWashStepHost.classify(-10.0)
        assertEquals(StepErrorCode.OK, r.errorCode)
        assertEquals(GlazeStage.CLAY.index, r.stageIndex)
    }

    @Test
    fun `拉坯阶落在第一二边界之间`() {
        val r = GlazeWashStepHost.classify(30.0)
        assertEquals(GlazeStage.THROW.index, r.stageIndex)
    }

    @Test
    fun `修坯阶落在第二三边界之间`() {
        val r = GlazeWashStepHost.classify(90.0)
        assertEquals(GlazeStage.TRIM.index, r.stageIndex)
    }

    @Test
    fun `施釉阶落在第三四边界之间`() {
        val r = GlazeWashStepHost.classify(150.0)
        assertEquals(GlazeStage.GLAZE.index, r.stageIndex)
    }

    @Test
    fun `入窑阶越过第四边界`() {
        val r = GlazeWashStepHost.classify(220.0)
        assertEquals(GlazeStage.KILN.index, r.stageIndex)
    }

    @Test
    fun `边界 B1 归高阶拉坯`() {
        val r = GlazeWashStepHost.classify(StepSpec.BOUNDARY_1)
        assertEquals(GlazeStage.THROW.index, r.stageIndex)
    }

    @Test
    fun `边界 B2 归高阶修坯`() {
        val r = GlazeWashStepHost.classify(StepSpec.BOUNDARY_2)
        assertEquals(GlazeStage.TRIM.index, r.stageIndex)
    }

    @Test
    fun `边界 B3 归高阶施釉`() {
        val r = GlazeWashStepHost.classify(StepSpec.BOUNDARY_3)
        assertEquals(GlazeStage.GLAZE.index, r.stageIndex)
    }

    @Test
    fun `边界 B4 归高阶入窑`() {
        val r = GlazeWashStepHost.classify(StepSpec.BOUNDARY_4)
        assertEquals(GlazeStage.KILN.index, r.stageIndex)
    }

    @Test
    fun `压边界条目标注 boundaryHit`() {
        val r = GlazeWashStepHost.classify(StepSpec.BOUNDARY_2)
        assertTrue(r.boundaryHit)
    }

    @Test
    fun `区间内部条目不标注压线`() {
        val r = GlazeWashStepHost.classify(90.0)
        assertFalse(r.boundaryHit)
    }

    @Test
    fun `NaN 进度量判定为非有限值`() {
        val r = GlazeWashStepHost.classify(Double.NaN)
        assertEquals(StepErrorCode.NON_FINITE, r.errorCode)
    }

    @Test
    fun `超量程上限返回越界`() {
        val r = GlazeWashStepHost.classify(320.0)
        assertEquals(StepErrorCode.OUT_OF_RANGE, r.errorCode)
    }

    @Test
    fun `低于量程下限返回越界`() {
        val r = GlazeWashStepHost.classify(-80.0)
        assertEquals(StepErrorCode.OUT_OF_RANGE, r.errorCode)
    }

    @Test
    fun `量程下限边界负五十可用落练泥`() {
        // 手算：判定式 `<RANGE_MIN` 才越界，-50.0 等值不小于下限 → OK；
        // 且 -50.0 < B1(0)，落 CLAY 阶。
        val r = GlazeWashStepHost.classify(StepSpec.RANGE_MIN)
        assertEquals(StepErrorCode.OK, r.errorCode)
        assertEquals(GlazeStage.CLAY.index, r.stageIndex)
    }

    @Test
    fun `量程上限边界三百可用落入窑`() {
        // 手算：判定式 `>RANGE_MAX` 才越界，300.0 等值不大于上限 → OK；
        // 且 300.0 ≥ B4(180)，落 KILN 阶。
        val r = GlazeWashStepHost.classify(StepSpec.RANGE_MAX)
        assertEquals(StepErrorCode.OK, r.errorCode)
        assertEquals(GlazeStage.KILN.index, r.stageIndex)
    }

    // 手算：量程判定 `<RANGE_MIN || >RANGE_MAX` 排他；紧邻界外第一值 -50.1<-50.0、
    // 300.1>300.0，均落 OUT_OF_RANGE。
    @Test
    fun `紧邻量程上下限外第一值判越界`() {
        assertEquals(StepErrorCode.OUT_OF_RANGE, GlazeWashStepHost.classify(-50.1).errorCode)
        assertEquals(StepErrorCode.OUT_OF_RANGE, GlazeWashStepHost.classify(300.1).errorCode)
    }

    @Test
    fun `重复同参判定幂等一致`() {
        val first = GlazeWashStepHost.classify(150.0)
        val second = GlazeWashStepHost.classify(150.0)
        assertEquals(first, second)
    }

    @Test
    fun `空列表统计返回零值`() {
        val stats = GlazeWashStepStats.summarize(emptyList())
        assertEquals(0, stats.totalCount)
        assertEquals(0, stats.boundaryHitCount)
        assertTrue(stats.stageShares.values.all { it == 0.0 })
    }

    @Test
    fun `批次分阶计数与占比一致`() {
        val results = GlazeWashStepHost.classifyAll(listOf(0.0, 60.0, 120.0, 180.0, 220.0))
        val stats = GlazeWashStepStats.summarize(results)
        assertEquals(5, stats.usableCount)
        assertEquals(1, stats.stageCounts[GlazeStage.THROW.index])
        // 180 恰为 B4 边界按规则归高阶入窑，220 亦入 KILN，故 KILN 计 2（与单测 B4→KILN 口径一致）。
        assertEquals(2, stats.stageCounts[GlazeStage.KILN.index])
        assertEquals(1.0, stats.stageShares.values.sum(), 1e-9)
    }

    @Test
    fun `边界复核接口与落阶结果一致`() {
        assertEquals(GlazeStage.TRIM, GlazeWashStepHost.stageAtBoundary(StepSpec.BOUNDARY_2))
        assertEquals(GlazeStage.GLAZE, GlazeWashStepHost.stageAtBoundary(StepSpec.BOUNDARY_3))
    }

    @Test
    fun `全部入窑才判定批次完工`() {
        val done = GlazeWashStepHost.classifyAll(listOf(180.0, 200.0))
        assertTrue(GlazeWashStepStats.allInKiln(done))
        val mixed = GlazeWashStepHost.classifyAll(listOf(60.0, 200.0))
        assertFalse(GlazeWashStepStats.allInKiln(mixed))
    }

    @Test
    fun `非法条目只留痕不进入阶序统计`() {
        val results = GlazeWashStepHost.classifyAll(listOf(Double.NaN, 150.0))
        val stats = GlazeWashStepStats.summarize(results)
        assertEquals(2, stats.totalCount)
        assertEquals(1, stats.usableCount)
        assertEquals(1, stats.invalidCount)
    }

    @Test
    fun `compareStage 阶序先后与同龄判等`() {
        assertTrue(GlazeWashStepHost.compareStage(30.0, 220.0) < 0)
        assertTrue(GlazeWashStepHost.compareStage(220.0, 30.0) > 0)
        assertEquals(0, GlazeWashStepHost.compareStage(150.0, 150.0))
    }

    @Test
    fun `isBehind 早于为真同阶不算落后`() {
        assertTrue(GlazeWashStepHost.isBehind(30.0, 220.0))
        assertFalse(GlazeWashStepHost.isBehind(150.0, 150.0))
    }

    @Test
    fun `progressInStage 阶内中点与越界兜底为零`() {
        assertEquals(0.5, GlazeWashStepHost.progressInStage(30.0), 1e-9)
        assertEquals(0.0, GlazeWashStepHost.progressInStage(-80.0), 1e-9)
        assertEquals(0.0, GlazeWashStepHost.progressInStage(Double.NaN), 1e-9)
    }

    @Test
    fun `stageBand 拉坯带与在册边界一致`() {
        assertEquals(StepSpec.BOUNDARY_1 to StepSpec.BOUNDARY_2, GlazeWashStepHost.stageBand(GlazeStage.THROW))
        assertEquals(4, GlazeWashStepHost.boundaryValues().size)
    }

    @Test
    fun `countOf 只计 OK 且空批次为零`() {
        val results = GlazeWashStepHost.classifyAll(listOf(Double.NaN, 150.0))
        assertEquals(1, GlazeWashStepStats.countOf(results, GlazeStage.GLAZE))
        assertEquals(0, GlazeWashStepStats.countOf(results, GlazeStage.CLAY))
        assertEquals(0, GlazeWashStepStats.countOf(emptyList(), GlazeStage.THROW))
    }

    @Test
    fun `orderedStageLabels 只列出现阶名且空批次为空`() {
        val results = GlazeWashStepHost.classifyAll(listOf(60.0, 220.0))
        assertEquals(listOf("修坯", "入窑"), GlazeWashStepStats.orderedStageLabels(results))
        assertEquals(emptyList<String>(), GlazeWashStepStats.orderedStageLabels(emptyList()))
    }

    @Test
    fun `averageStageIndex 空批次回退首阶`() {
        assertEquals(1.0, GlazeWashStepStats.averageStageIndex(emptyList()), 1e-9)
        val results = GlazeWashStepHost.classifyAll(listOf(150.0, 150.0))
        assertEquals(4.0, GlazeWashStepStats.averageStageIndex(results), 1e-9)
    }

    @Test
    fun `invalidRate 空批次为零半合法半非法为半`() {
        assertEquals(0.0, GlazeWashStepStats.invalidRate(emptyList()), 1e-9)
        val results = GlazeWashStepHost.classifyAll(listOf(Double.NaN, 150.0))
        assertEquals(0.5, GlazeWashStepStats.invalidRate(results), 1e-9)
    }

    @Test
    fun `adjacentTransitionCount 单点不足两条记零相邻记一`() {
        assertEquals(0, GlazeWashStepStats.adjacentTransitionCount(GlazeWashStepHost.classifyAll(listOf(30.0))))
        val adjacent = GlazeWashStepHost.classifyAll(listOf(30.0, 60.0))
        assertEquals(1, GlazeWashStepStats.adjacentTransitionCount(adjacent))
    }

    @Test
    fun `stageRatioList 与 stageCountList 恒为五阶空批次全零`() {
        assertEquals(5, GlazeWashStepStats.stageRatioList(emptyList()).size)
        assertEquals(5, GlazeWashStepStats.stageCountList(emptyList()).size)
        assertTrue(GlazeWashStepStats.stageRatioList(emptyList()).all { it == 0.0 })
        assertTrue(GlazeWashStepStats.stageCountList(emptyList()).all { it == 0 })
    }

    @Test
    fun `isUsable accepts only OK entries`() {
        assertTrue(GlazeWashStepHost.isUsable(GlazeWashStepHost.classify(150.0)))
        assertFalse(GlazeWashStepHost.isUsable(GlazeWashStepHost.classify(Double.NaN)))
        assertFalse(GlazeWashStepHost.isUsable(GlazeWashStepHost.classify(320.0)))
    }

    @Test
    fun `isAdjacent links only consecutive stages`() {
        assertTrue(GlazeWashStepHost.isAdjacent(GlazeStage.CLAY, GlazeStage.THROW))
        assertTrue(GlazeWashStepHost.isAdjacent(GlazeStage.THROW, GlazeStage.TRIM))
        assertFalse(GlazeWashStepHost.isAdjacent(GlazeStage.CLAY, GlazeStage.TRIM))
    }

    @Test
    fun `averageMetricPerStage and onTimeCount settle on midpoint entries`() {
        val results = GlazeWashStepHost.classifyAll(listOf(30.0, 90.0, 150.0))
        val perStage = GlazeWashStepStats.averageMetricPerStage(results)
        assertEquals(30.0, perStage[GlazeStage.THROW.index] ?: -1.0, 1e-9)
        assertEquals(90.0, perStage[GlazeStage.TRIM.index] ?: -1.0, 1e-9)
        assertEquals(150.0, perStage[GlazeStage.GLAZE.index] ?: -1.0, 1e-9)
        assertEquals(0.0, perStage[GlazeStage.CLAY.index] ?: -1.0, 1e-9)
        assertEquals(3, GlazeWashStepStats.onTimeCount(results))
    }
}
