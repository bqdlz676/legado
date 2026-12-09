package io.legado.app.core.host.seedbedstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 采制阶段判定测试：覆盖五阶正例、四条边界归属、非法入参、幂等与空态统计。 */
class SeedbedstepHostTest {

    private val host = SeedbedstepHost()
    private val stats = SeedbedstepStats()

    @Test
    fun `高含水率落入育苗阶`() {
        val state = host.classify(StepInput(80.0))
        assertTrue(state.ok)
        assertEquals(BedStage.SEEDLING, state.stage)
    }

    @Test
    fun `中高含水率落入移栽阶`() {
        val state = host.classify(StepInput(50.0))
        assertEquals(BedStage.TRANSPLANT, state.stage)
    }

    @Test
    fun `中等含水率落入采收阶`() {
        val state = host.classify(StepInput(40.0))
        assertEquals(BedStage.HARVEST, state.stage)
    }

    @Test
    fun `偏低含水率落入曝晒阶`() {
        val state = host.classify(StepInput(20.0))
        assertEquals(BedStage.SUNDRY, state.stage)
    }

    @Test
    fun `低含水率落入封藏阶`() {
        val state = host.classify(StepInput(5.0))
        assertEquals(BedStage.SEAL, state.stage)
    }

    @Test
    fun `边界六十归干燥下一阶移栽`() {
        // 归属写死：分界值归入含水率更低的下一阶，60 不算育苗。
        val state = host.classify(StepInput(BOUND_60))
        assertEquals(BedStage.TRANSPLANT, state.stage)
        assertTrue(state.boundary)
    }

    @Test
    fun `边界四十五归干燥下一阶采收`() {
        val state = host.classify(StepInput(BOUND_45))
        assertEquals(BedStage.HARVEST, state.stage)
        assertTrue(state.boundary)
    }

    @Test
    fun `边界三十归干燥下一阶曝晒`() {
        val state = host.classify(StepInput(BOUND_30))
        assertEquals(BedStage.SUNDRY, state.stage)
        assertTrue(state.boundary)
    }

    @Test
    fun `边界十二归干燥下一阶封藏`() {
        val state = host.classify(StepInput(BOUND_12))
        assertEquals(BedStage.SEAL, state.stage)
        assertTrue(state.boundary)
    }

    @Test
    fun `非边界批次临界标记为假`() {
        val state = host.classify(StepInput(50.0))
        assertFalse(state.boundary)
    }

    @Test
    fun `含水率为 NaN 回落非有限错误码`() {
        val state = host.classify(StepInput(Double.NaN))
        assertFalse(state.ok)
        assertEquals(StepErr.ERR_NAN, state.errorCode)
        assertNull(state.stage)
    }

    @Test
    fun `负含水率回落负值错误码`() {
        val state = host.classify(StepInput(-1.0))
        assertEquals(StepErr.ERR_NEGATIVE, state.errorCode)
    }

    @Test
    fun `超百分之一百回落超界错误码`() {
        val state = host.classify(StepInput(101.0))
        assertEquals(StepErr.ERR_OVER_100, state.errorCode)
    }

    @Test
    fun `零含水率归入封藏阶且为合法`() {
        val state = host.classify(StepInput(0.0))
        assertTrue(state.ok)
        assertEquals(BedStage.SEAL, state.stage)
    }

    @Test
    fun `满百分之一百仍为合法并落入育苗阶`() {
        val state = host.classify(StepInput(MOISTURE_MAX))
        assertTrue(state.ok)
        assertEquals(BedStage.SEEDLING, state.stage)
    }

    @Test
    fun `同一含水率两次判定幂等一致`() {
        val first = host.classify(StepInput(40.0, "B1"))
        val second = host.classify(StepInput(40.0, "B1"))
        assertEquals(first, second)
    }

    @Test
    fun `空批次统计等于 Empty 兜底`() {
        assertEquals(StepStats.Empty, stats.summarize(emptyList()))
    }

    @Test
    fun `统计汇总各阶计数与占比`() {
        val results = host.classifyAll(
            listOf(
                StepInput(80.0),
                StepInput(50.0),
                StepInput(5.0),
                StepInput(-1.0),
            )
        )
        val snapshot = stats.summarize(results)
        assertEquals(4, snapshot.sampleCount)
        assertEquals(3, snapshot.okCount)
        assertEquals(1, snapshot.failCount)
        assertEquals(1, snapshot.byStage[BedStage.SEEDLING.code])
        assertEquals(1, snapshot.byStage[BedStage.TRANSPLANT.code])
        assertEquals(1, snapshot.byStage[BedStage.SEAL.code])
        assertEquals(1.0 / 3.0, snapshot.stageRatio[BedStage.SEAL.code]!!, 1e-9)
    }

    @Test
    fun `空阶段标签回落空串`() {
        assertEquals("", host.labelOf(null))
    }

    @Test
    fun `按阶段计数只统计成功批次`() {
        val results = host.classifyAll(listOf(StepInput(5.0), StepInput(-1.0)))
        assertEquals(1, stats.countOfStage(results, BedStage.SEAL))
    }
}
