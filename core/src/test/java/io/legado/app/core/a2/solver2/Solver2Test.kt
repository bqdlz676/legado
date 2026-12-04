package io.legado.app.core.a2.solver2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * solver2 三件（Relax / Heat / SolverStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：雅可比双缓冲松弛；固定节点保持 Dirichlet；
 * 松弛因子越界回落 1 标 invalid；超最大步数未收敛标 notConverged 返当前场；
 * 热扩散显式格式，r>0.5 标 unstable 并自动缩 dt；dx/dt/alpha 非正判 invalid；
 * 统计求解次数、三类边界计数、平均步数与残差终值对账。
 */
class Solver2Test {

    /** 正常：两端固定的一维场松弛后收敛到阈值内，不标未收敛。 */
    @Test
    fun relaxConvergesToFixedBoundaries() {
        val initial = listOf(listOf(0.0, 0.0, 0.0))
        val fixed: List<List<Double?>> = listOf(listOf(1.0, null, 3.0))
        val result = JacobiRelax.relax(initial, fixed, maxSteps = 100, tolerance = 1e-6, omega = 1.0)
        assertFalse(result.invalid)
        assertFalse(result.notConverged)
        assertTrue(result.iterations < 100)
        assertEquals(1.0, result.field[0][0], 1e-12)
        assertEquals(3.0, result.field[0][2], 1e-12)
    }

    /** 边界：只给一步且阈值为 0，未达收敛标 notConverged，回送当前场。 */
    @Test
    fun relaxExhaustsStepsMarksNotConverged() {
        val initial = listOf(listOf(0.0, 0.0, 0.0))
        val fixed: List<List<Double?>> = listOf(listOf(1.0, null, 3.0))
        val result = JacobiRelax.relax(initial, fixed, maxSteps = 1, tolerance = 0.0, omega = 1.0)
        assertTrue(result.notConverged)
        assertEquals(1, result.iterations)
        assertTrue(result.residual > 0.0)
    }

    /** 非法：松弛因子 ≤0 判 invalid，内部回落 1 继续求解，不抛异常。 */
    @Test
    fun relaxOmegaNonPositiveIsInvalidFallbackToOne() {
        val initial = listOf(listOf(0.0, 0.0, 0.0))
        val fixed: List<List<Double?>> = listOf(listOf(1.0, null, 1.0))
        val result = JacobiRelax.relax(initial, fixed, maxSteps = 5, tolerance = 1e-6, omega = -0.5)
        assertTrue(result.invalid)
        assertFalse(result.field.isEmpty())
    }

    /** 非法：松弛因子 ≥2 判 invalid，回落 1。 */
    @Test
    fun relaxOmegaAtLeastTwoIsInvalid() {
        val initial = listOf(listOf(0.0, 0.0))
        val fixed: List<List<Double?>> = listOf(listOf(null, null))
        val result = JacobiRelax.relax(initial, fixed, maxSteps = 5, tolerance = 1e-6, omega = 2.0)
        assertTrue(result.invalid)
    }

    /** 非法：固定条件表形状与初始场不齐判 invalid，回送初始场副本。 */
    @Test
    fun relaxShapeMismatchIsInvalid() {
        val initial = listOf(listOf(0.0, 0.0, 0.0))
        val fixed: List<List<Double?>> = listOf(listOf(1.0, null))
        val result = JacobiRelax.relax(initial, fixed, maxSteps = 5, tolerance = 1e-6, omega = 1.0)
        assertTrue(result.invalid)
        assertEquals(initial, result.field)
    }

    /** 正常：稳定参数下扩散一步，内部点按 r 加权更新，端点不动。 */
    @Test
    fun heatDiffusesOneStepStably() {
        val initial = listOf(0.0, 1.0, 1.0, 0.0)
        val result = HeatDiffusion.diffuse(initial, alpha = 1.0, dx = 1.0, dt = 0.25, steps = 1)
        assertFalse(result.invalid)
        assertFalse(result.unstable)
        assertEquals(0.75, result.temperatures[1], 1e-12)
        assertEquals(0.75, result.temperatures[2], 1e-12)
        assertEquals(0.0, result.temperatures[0], 1e-12)
    }

    /** 边界：r>0.5 标 unstable，dt 自动压到稳定上限 0.5·dx²/α。 */
    @Test
    fun heatUnstableShrinksDt() {
        val initial = listOf(0.0, 1.0, 0.0)
        val result = HeatDiffusion.diffuse(initial, alpha = 1.0, dx = 1.0, dt = 1.0, steps = 1)
        assertTrue(result.unstable)
        assertEquals(0.5, result.effectiveDt, 1e-12)
        assertFalse(result.invalid)
    }

    /** 非法：dx ≤0 判 invalid，回送初始序列。 */
    @Test
    fun heatNonPositiveDxIsInvalid() {
        val result = HeatDiffusion.diffuse(listOf(0.0, 1.0, 0.0), 1.0, dx = 0.0, dt = 0.25, steps = 1)
        assertTrue(result.invalid)
    }

    /** 非法：dt ≤0 判 invalid。 */
    @Test
    fun heatNonPositiveDtIsInvalid() {
        val result = HeatDiffusion.diffuse(listOf(0.0, 1.0, 0.0), 1.0, dx = 1.0, dt = -0.1, steps = 1)
        assertTrue(result.invalid)
    }

    /** 正常：多步扩散后端点仍固定，内部趋于平坦。 */
    @Test
    fun heatEndpointsStayFixedAfterSteps() {
        val initial = listOf(0.0, 1.0, 1.0, 1.0, 0.0)
        val result = HeatDiffusion.diffuse(initial, alpha = 1.0, dx = 1.0, dt = 0.25, steps = 20)
        assertFalse(result.invalid)
        assertEquals(0.0, result.temperatures.first(), 1e-12)
        assertEquals(0.0, result.temperatures.last(), 1e-12)
        assertTrue(result.temperatures[2] in 0.0..1.0)
    }

    /** 非法：空序列判 invalid，不除零不抛异常。 */
    @Test
    fun heatEmptySequenceIsInvalid() {
        val result = HeatDiffusion.diffuse(emptyList(), 1.0, 1.0, 0.25, steps = 1)
        assertTrue(result.invalid)
    }

    /** 统计：收敛/未收敛/缩步/非法四类事件入账，平均步数与残差终值对账。 */
    @Test
    fun recorderAggregatesSolverEvents() {
        val recorder = SolverStatsRecorder()

        val ok = JacobiRelax.relax(
            listOf(listOf(0.0, 0.0, 0.0)),
            listOf(listOf(1.0, null, 1.0)),
            maxSteps = 100, tolerance = 1e-6, omega = 1.0,
        )
        val stuck = JacobiRelax.relax(
            listOf(listOf(0.0, 0.0, 0.0)),
            listOf(listOf(1.0, null, 1.0)),
            maxSteps = 1, tolerance = 0.0, omega = 1.0,
        )
        val hot = HeatDiffusion.diffuse(listOf(0.0, 1.0, 0.0), 1.0, 1.0, 1.0, steps = 1)
        val bad = HeatDiffusion.diffuse(emptyList(), 1.0, -1.0, 0.25, steps = 1)

        recorder.recordRelax(ok)
        recorder.recordRelax(stuck)
        recorder.recordHeat(hot)
        recorder.recordHeat(bad)

        val stats = recorder.snapshot()
        assertEquals(3L, stats.solveCount)
        assertEquals(1L, stats.notConvergedCount)
        assertEquals(1L, stats.unstableCount)
        assertEquals(1L, stats.invalidCount)
        assertTrue(stats.avgIterations > 0.0)
        assertTrue(stats.finalResidual >= 0.0)
    }
}
