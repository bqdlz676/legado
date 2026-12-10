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
        assertEquals(1, stats.stageCounts[GlazeStage.KILN.index])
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
}
