package io.legado.app.core.host.millroundstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 凿齿分阶 Host 单测：覆盖五阶落段、四档边界归高阶、非法入参、幂等、等值归属与聚合。
 */
class MillRoundStepHostTest {

    private val host = MillRoundStepHost()

    @Test
    fun `浅齿深落入选石阶`() {
        val result = host.classify(StepInput(0.5))
        assertEquals(StepError.OK, result.code)
        assertEquals(StepStage.SELECT_STONE, result.stage)
    }

    @Test
    fun `中浅齿深入开料阶`() {
        val result = host.classify(StepInput(1.5))
        assertEquals(StepStage.ROUGH_BLOCK, result.stage)
    }

    @Test
    fun `中等齿深入凿齿阶`() {
        val result = host.classify(StepInput(3.0))
        assertEquals(StepStage.CHISEL_TOOTH, result.stage)
    }

    @Test
    fun `中深齿深入合盘阶`() {
        val result = host.classify(StepInput(4.5))
        assertEquals(StepStage.MATE_PAIR, result.stage)
    }

    @Test
    fun `深齿深入校轴阶`() {
        val result = host.classify(StepInput(6.0))
        assertEquals(StepStage.TRUE_AXIS, result.stage)
    }

    @Test
    fun `边界 1 0 归高阶开料`() {
        val result = host.classify(StepInput(1.0))
        assertEquals(StepStage.ROUGH_BLOCK, result.stage)
        assertEquals(1.0, result.boundaryHit!!, 1e-9)
    }

    @Test
    fun `边界 2 5 归高阶凿齿`() {
        val result = host.classify(StepInput(2.5))
        assertEquals(StepStage.CHISEL_TOOTH, result.stage)
        assertEquals(2.5, result.boundaryHit!!, 1e-9)
    }

    @Test
    fun `边界 4 0 归高阶合盘`() {
        val result = host.classify(StepInput(4.0))
        assertEquals(StepStage.MATE_PAIR, result.stage)
        assertEquals(4.0, result.boundaryHit!!, 1e-9)
    }

    @Test
    fun `边界 5 5 归高阶校轴`() {
        val result = host.classify(StepInput(5.5))
        assertEquals(StepStage.TRUE_AXIS, result.stage)
        assertEquals(5.5, result.boundaryHit!!, 1e-9)
    }

    @Test
    fun `负齿深判非法不抛异常`() {
        val result = host.classify(StepInput(-2.0))
        assertEquals(StepError.ERR_NEGATIVE, result.code)
        assertNull(result.stage)
    }

    @Test
    fun `齿深 NaN 判非有限值`() {
        val result = host.classify(StepInput(Double.NaN))
        assertEquals(StepError.ERR_NON_FINITE, result.code)
        assertNull(result.stage)
    }

    @Test
    fun `极巨齿深仍入校轴阶`() {
        val result = host.classify(StepInput(9999.0))
        assertEquals(StepStage.TRUE_AXIS, result.stage)
    }

    @Test
    fun `零齿深落入选石阶`() {
        val result = host.classify(StepInput(0.0))
        assertEquals(StepStage.SELECT_STONE, result.stage)
    }

    @Test
    fun `同一份齿深两次判定一致（幂等）`() {
        val first = host.classify(StepInput(3.0))
        val second = host.classify(StepInput(3.0))
        assertEquals(first, second)
    }

    @Test
    fun `等值归属：相同齿深两次同阶`() {
        val a = host.classify(StepInput(2.5)).stage
        val b = host.classify(StepInput(2.5)).stage
        assertEquals(a, b)
    }

    @Test
    fun `边界两侧落入不同阶`() {
        val below = host.classify(StepInput(0.9999)).stage
        val at = host.classify(StepInput(1.0)).stage
        assertTrue(below != at)
    }

    @Test
    fun `聚合器空态无阶次计数`() {
        val stats = StepStatsAggregator().summarize()
        assertEquals(0, stats.total)
        assertTrue(stats.countsByStage.isEmpty())
    }

    @Test
    fun `聚合器按阶次累计分布`() {
        val aggregator = StepStatsAggregator()
        aggregator.add(host.classify(StepInput(0.5)))
        aggregator.add(host.classify(StepInput(3.0)))
        aggregator.add(host.classify(StepInput(3.2)))
        val stats = aggregator.summarize()
        assertEquals(3, stats.success)
        assertEquals(1, stats.countsByStage[StepStage.SELECT_STONE.index] ?: 0)
        assertEquals(2, stats.countsByStage[StepStage.CHISEL_TOOTH.index] ?: 0)
    }

    @Test
    fun `四档边界顺序与工艺一致`() {
        val boundaries = host.boundaries()
        assertEquals(listOf(1.0, 2.5, 4.0, 5.5), boundaries)
        assertNotNull(StepStage.byIndex(3))
    }
}
