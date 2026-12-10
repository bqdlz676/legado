package io.legado.app.core.host.blendcinnabarstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 捣硃分阶自测。
 * 覆盖：五阶落阶、四档边界值归高阶、非法入参、幂等、统计分阶计数与非法隔离。
 */
class BlendCinnabarStepHostTest {

    private val host = BlendCinnabarStepHost()

    @Test
    fun `散料归入研硃阶`() {
        val r = host.classify(10.0)
        assertEquals(StepCode.OK, r.code)
        assertEquals(STAGE_GRIND, r.stageIndex)
    }

    @Test
    fun `边界二十归高阶配油`() {
        // 写死口径：恰等于 20 归配油，不归研硃。
        val r = host.classify(BOUNDARY_1)
        assertEquals(STAGE_OIL, r.stageIndex)
    }

    @Test
    fun `配油阶区间内落阶`() {
        val r = host.classify(30.0)
        assertEquals(STAGE_OIL, r.stageIndex)
    }

    @Test
    fun `边界四十归高阶捣揉`() {
        val r = host.classify(BOUNDARY_2)
        assertEquals(STAGE_POUND, r.stageIndex)
    }

    @Test
    fun `捣揉阶区间内落阶`() {
        val r = host.classify(50.0)
        assertEquals(STAGE_POUND, r.stageIndex)
    }

    @Test
    fun `边界六十归高阶入盒`() {
        val r = host.classify(BOUNDARY_3)
        assertEquals(STAGE_FILL, r.stageIndex)
    }

    @Test
    fun `入盒阶区间内落阶`() {
        val r = host.classify(70.0)
        assertEquals(STAGE_FILL, r.stageIndex)
    }

    @Test
    fun `边界八十归高阶封盖`() {
        val r = host.classify(BOUNDARY_4)
        assertEquals(STAGE_SEAL, r.stageIndex)
    }

    @Test
    fun `满分稠度归入封盖阶`() {
        val r = host.classify(MAX_CONSISTENCY)
        assertEquals(STAGE_SEAL, r.stageIndex)
    }

    @Test
    fun `NaN 稠度判非法不抛异常`() {
        val r = host.classify(Double.NaN)
        assertEquals(StepCode.ERR_NAN, r.code)
        assertEquals(0, r.stageIndex)
    }

    @Test
    fun `负稠度判低限越界`() {
        val r = host.classify(-5.0)
        assertEquals(StepCode.ERR_LOW, r.code)
    }

    @Test
    fun `超百稠度判高限越界`() {
        val r = host.classify(120.0)
        assertEquals(StepCode.ERR_HIGH, r.code)
    }

    @Test
    fun `同稠度两次落阶一致幂等`() {
        val first = host.classify(55.0)
        val second = host.classify(55.0)
        assertEquals(first.stageIndex, second.stageIndex)
        assertEquals(first.stageName, second.stageName)
    }

    @Test
    fun `统计各阶分别计数`() {
        val stats = BlendCinnabarStepStats()
        stats.record(host.classify(10.0))
        stats.record(host.classify(30.0))
        stats.record(host.classify(30.0))
        val s = stats.snapshot()
        assertEquals(3, s.validCalls)
        assertEquals(1, stats.countOf(STAGE_GRIND))
        assertEquals(2, stats.countOf(STAGE_OIL))
    }

    @Test
    fun `非法样不计入任何工序阶`() {
        val stats = BlendCinnabarStepStats()
        stats.record(host.classify(Double.NaN))
        stats.record(host.classify(-1.0))
        val s = stats.snapshot()
        assertEquals(2, s.invalidCalls)
        assertEquals(0, s.validCalls)
        assertTrue(s.stageCounts.all { it == 0 })
    }

    @Test
    fun `积压阶取计数最多者`() {
        val stats = BlendCinnabarStepStats()
        stats.record(host.classify(90.0))
        stats.record(host.classify(90.0))
        stats.record(host.classify(50.0))
        assertEquals(STAGE_SEAL, stats.snapshot().busiestStage)
    }

    @Test
    fun `统计重置后阶次归零`() {
        val stats = BlendCinnabarStepStats()
        stats.record(host.classify(10.0))
        stats.reset()
        assertEquals(0, stats.snapshot().totalCalls)
    }

    @Test
    fun `距下一阶差值与末阶哨兵`() {
        assertEquals(10.0, host.distanceToNext(10.0), 1e-9)
        assertEquals(10.0, host.distanceToNext(30.0), 1e-9)
        assertEquals(0.0, host.distanceToNext(90.0), 1e-9)
        assertEquals(-1.0, host.distanceToNext(-5.0), 1e-9)
        assertEquals(-1.0, host.distanceToNext(Double.NaN), 1e-9)
    }

    @Test
    fun `边界判定与阶名区间`() {
        assertTrue(host.isBoundary(BOUNDARY_1))
        assertTrue(host.isBoundary(BOUNDARY_4))
        assertTrue(!host.isBoundary(15.0))
        assertTrue(!host.isBoundary(Double.NaN))
        val grind = host.classify(10.0)
        assertEquals(0.0, grind.lowerBound, 1e-9)
        assertEquals(BOUNDARY_1, grind.upperBound, 1e-9)
        assertTrue(host.describeStage(STAGE_GRIND).isNotEmpty())
        assertEquals("", host.describeStage(99))
        val interval = host.stageInterval(STAGE_OIL)
        assertEquals(BOUNDARY_1, interval.lower, 1e-9)
        assertEquals(BOUNDARY_2, interval.upper, 1e-9)
        assertEquals(0, host.stageInterval(99).index)
    }

    @Test
    fun `中值与上下阶号收口`() {
        assertEquals(10.0, host.medianOf(STAGE_GRIND), 1e-9)
        assertEquals(90.0, host.medianOf(STAGE_SEAL), 1e-9)
        assertEquals(-1.0, host.medianOf(99), 1e-9)
        assertEquals(STAGE_OIL, host.nextStageOf(STAGE_GRIND))
        assertEquals(0, host.nextStageOf(STAGE_SEAL))
        assertEquals(0, host.nextStageOf(0))
        assertTrue(host.isLastStage(STAGE_SEAL))
        assertTrue(!host.isLastStage(STAGE_GRIND))
    }

    @Test
    fun `统计占比最少阶与只读别名`() {
        val stats = BlendCinnabarStepStats()
        stats.record(host.classify(10.0))
        stats.record(host.classify(30.0))
        stats.record(host.classify(30.0))
        val s = stats.snapshot()
        assertEquals(3, stats.totalCallsCount())
        assertEquals(0, stats.invalidCallsCount())
        assertEquals(STAGE_OIL, s.lastStage)
        assertEquals(2.0 / 3.0, stats.occupancyOf(STAGE_OIL), 1e-9)
        assertEquals(1.0 / 3.0, stats.occupancyOf(STAGE_GRIND), 1e-9)
        assertEquals(0.0, stats.occupancyOf(99), 1e-9)
        assertEquals(0.0, stats.invalidRatio(), 1e-9)
        assertEquals(1.0, stats.validRatio(), 1e-9)
        assertEquals(STAGE_POUND, stats.leastOccupiedStage())
        assertEquals(5, stats.stageCount())
        assertEquals(6, stats.stageTally().size)
    }

    @Test
    fun `平局积压阶取小号空批派生率归零`() {
        val stats = BlendCinnabarStepStats()
        listOf(10.0, 30.0, 50.0, 70.0, 90.0).forEach { stats.record(host.classify(it)) }
        assertEquals(STAGE_GRIND, stats.snapshot().busiestStage)
        val empty = BlendCinnabarStepStats()
        assertEquals(0, empty.snapshot().validCalls)
        assertEquals(0.0, empty.invalidRatio(), 1e-9)
        assertEquals(0.0, empty.validRatio(), 1e-9)
        assertEquals(0, empty.leastOccupiedStage())
    }
}
