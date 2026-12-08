package io.legado.app.core.host.gearwheelstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分阶宿主测试：正例 / 边界归属 / 非法三类齐；断言落到阶号或错误码，不留占位。
 */
class GearwheelstepHostTest {

    private fun host() = GearwheelstepHost(0L)

    @Test
    fun `低传动比落引水阶`() {
        val result = host().evaluate(0.5, 20, 40) as StepResult.Assigned
        assertEquals(Stage.Diversion, result.assigned.stage)
    }

    @Test
    fun `中二低传动比落冲轮阶`() {
        val result = host().evaluate(2.0, 20, 40) as StepResult.Assigned
        assertEquals(Stage.Impulse, result.assigned.stage)
    }

    @Test
    fun `中传动比落啮合阶`() {
        val result = host().evaluate(4.0, 20, 40) as StepResult.Assigned
        assertEquals(Stage.Mesh, result.assigned.stage)
    }

    @Test
    fun `中上传动比落上扇阶`() {
        val result = host().evaluate(8.0, 20, 40) as StepResult.Assigned
        assertEquals(Stage.UpperStone, result.assigned.stage)
    }

    @Test
    fun `高传动比落下扇阶`() {
        val result = host().evaluate(12.0, 20, 40) as StepResult.Assigned
        assertEquals(Stage.LowerStone, result.assigned.stage)
    }

    @Test
    fun `边界 1 归高阶冲轮`() {
        val result = host().evaluate(1.0, 20, 40) as StepResult.Assigned
        assertEquals(Stage.Impulse, result.assigned.stage)
    }

    @Test
    fun `边界 3 归高阶啮合`() {
        val result = host().evaluate(3.0, 20, 40) as StepResult.Assigned
        assertEquals(Stage.Mesh, result.assigned.stage)
    }

    @Test
    fun `边界 6 归高阶上扇`() {
        val result = host().evaluate(6.0, 20, 40) as StepResult.Assigned
        assertEquals(Stage.UpperStone, result.assigned.stage)
    }

    @Test
    fun `边界 10 归高阶下扇`() {
        val result = host().evaluate(10.0, 20, 40) as StepResult.Assigned
        assertEquals(Stage.LowerStone, result.assigned.stage)
    }

    @Test
    fun `传动比 NaN 判非数值`() {
        val result = host().evaluate(Double.NaN, 20, 40)
        assertEquals(StepCode.NaNDetected, (result as StepResult.Rejected).code)
    }

    @Test
    fun `传动比零判非法比值`() {
        val result = host().evaluate(0.0, 20, 40)
        assertEquals(StepCode.RatioInvalid, (result as StepResult.Rejected).code)
    }

    @Test
    fun `负传动比判非法比值`() {
        val result = host().evaluate(-2.0, 20, 40)
        assertEquals(StepCode.RatioInvalid, (result as StepResult.Rejected).code)
    }

    @Test
    fun `主动轮齿数零判非法齿数`() {
        val result = host().evaluate(2.0, 0, 40)
        assertEquals(StepCode.TeethInvalid, (result as StepResult.Rejected).code)
    }

    @Test
    fun `齿数折算比等于从动比主动`() {
        val result = host().evaluate(2.0, 20, 40) as StepResult.Assigned
        assertEquals(2.0, result.assigned.teethRatio, 1e-9)
    }

    @Test
    fun `同参两次落阶幂等`() {
        val h = host()
        val first = h.evaluate(4.0, 20, 40) as StepResult.Assigned
        val second = h.evaluate(4.0, 20, 40) as StepResult.Assigned
        assertEquals(first.assigned.stage, second.assigned.stage)
        assertEquals(first.assigned.crossedBoundary, second.assigned.crossedBoundary)
    }

    @Test
    fun `重置后状态回空且统计回基线`() {
        val h = host()
        h.evaluate(4.0, 20, 40)
        h.reset()
        assertTrue(h.state() is StepState.Idle)
        assertEquals(StepStats.Empty.assignedCount, h.stats().assignedCount)
    }

    @Test
    fun `批量落阶按阶累加计数`() {
        val h = host()
        val results = h.evaluateAll(
            listOf(
                StepSpec(2.0, 20, 40),
                StepSpec(8.0, 20, 40),
                StepSpec(4.0, 20, 40)
            )
        )
        assertEquals(3, results.size)
        assertEquals(3, h.stats().assignedCount)
        assertEquals(1, h.stats().countOf(Stage.UpperStone))
    }

    @Test
    fun `空态统计基线未落阶`() {
        assertEquals(-1, host().stats().lastStageIndex)
    }

    @Test
    fun `超上限传动比判越界`() {
        val result = host().evaluate(101.0, 20, 40)
        assertEquals(StepCode.OutOfRange, (result as StepResult.Rejected).code)
    }

    @Test
    fun `阶序对照靠后者居后`() {
        val h = host()
        assertEquals(1, h.compareStage(Stage.LowerStone, Stage.Mesh))
        assertEquals(-1, h.compareStage(Stage.Impulse, Stage.LowerStone))
        assertEquals(0, h.compareStage(Stage.Mesh, Stage.Mesh))
    }

    @Test
    fun `批量混入判废条目不拖累其余落阶`() {
        val h = host()
        val results = h.evaluateAll(
            listOf(
                StepSpec(2.0, 20, 40),
                StepSpec(0.0, 20, 40),
                StepSpec(8.0, 20, 40)
            )
        )
        assertEquals(3, results.size)
        assertEquals(2, h.stats().assignedCount)
        assertEquals(1, h.stats().countOf(Stage.Impulse))
        assertEquals(1, h.stats().countOf(Stage.UpperStone))
        assertTrue(results[1] is StepResult.Rejected)
    }

    @Test
    fun `齿数不匹配与贴边落阶记降级`() {
        val h = host()
        val mismatch = h.evaluate(2.0, 20, 30) as StepResult.Assigned
        assertTrue(h.state() is StepState.Degraded)
        assertEquals(1.5, mismatch.assigned.teethRatio, 1e-9)

        val edge = h.evaluate(1.0, 20, 40)
        assertTrue(edge is StepResult.Assigned)
        assertTrue(h.state() is StepState.Degraded)
    }
}
