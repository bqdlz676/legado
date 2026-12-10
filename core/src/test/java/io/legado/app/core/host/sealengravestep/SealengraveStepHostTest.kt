package io.legado.app.core.host.sealengravestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 刻印分阶测试：五阶正例、四档边界归属、非法入参、幂等、空态齐套。
 * 口径：边界值归属写死为高阶，断言逐一对回宿主规则。
 */
class SealengraveStepHostTest {

    private val host = SealengraveStepHost()

    @Test
    fun `浅刻落磨石阶`() {
        val result = host.assign(StepSpec(0.1, 3))
        assertTrue(result is StepResult.Assigned)
        assertEquals(CarveStage.GRIND, (result as StepResult.Assigned).assignment.stage)
    }

    @Test
    fun `中等偏浅落上稿阶`() {
        val result = host.assign(StepSpec(0.5, 3))
        assertEquals(CarveStage.DRAFT, (result as StepResult.Assigned).assignment.stage)
    }

    @Test
    fun `冲切深度落冲切阶`() {
        val result = host.assign(StepSpec(1.1, 3))
        assertEquals(CarveStage.PUNCH, (result as StepResult.Assigned).assignment.stage)
    }

    @Test
    fun `修边深度落修边阶`() {
        val result = host.assign(StepSpec(1.8, 3))
        assertEquals(CarveStage.TRIM, (result as StepResult.Assigned).assignment.stage)
    }

    @Test
    fun `最深落钤印阶`() {
        val result = host.assign(StepSpec(3.0, 3))
        assertEquals(CarveStage.IMPRESS, (result as StepResult.Assigned).assignment.stage)
    }

    @Test
    fun `第一边界零点三归高阶上稿`() {
        val result = host.assign(StepSpec(STEP_BOUND_1, 3))
        val a = (result as StepResult.Assigned).assignment
        assertEquals(CarveStage.DRAFT, a.stage)
        assertTrue(a.boundaryHit)
    }

    @Test
    fun `第二边界零点八归高阶冲切`() {
        val result = host.assign(StepSpec(STEP_BOUND_2, 3))
        val a = (result as StepResult.Assigned).assignment
        assertEquals(CarveStage.PUNCH, a.stage)
        assertTrue(a.boundaryHit)
    }

    @Test
    fun `第三边界一点五归高阶修边`() {
        val result = host.assign(StepSpec(STEP_BOUND_3, 3))
        val a = (result as StepResult.Assigned).assignment
        assertEquals(CarveStage.TRIM, a.stage)
        assertTrue(a.boundaryHit)
    }

    @Test
    fun `第四边界二点二归高阶钤印`() {
        val result = host.assign(StepSpec(STEP_BOUND_4, 3))
        val a = (result as StepResult.Assigned).assignment
        assertEquals(CarveStage.IMPRESS, a.stage)
        assertTrue(a.boundaryHit)
    }

    @Test
    fun `零深落磨石阶且不记压界`() {
        val result = host.assign(StepSpec(0.0, 3))
        val a = (result as StepResult.Assigned).assignment
        assertEquals(CarveStage.GRIND, a.stage)
        assertFalse(a.boundaryHit)
    }

    @Test
    fun `刻深为 NaN 返回非数错误码`() {
        val result = host.assign(StepSpec(Double.NaN, 3))
        assertTrue(result is StepResult.Rejected)
        assertEquals(StepErrorCode.DEPTH_NAN, (result as StepResult.Rejected).code)
    }

    @Test
    fun `刻深为负返回负深错误码`() {
        val result = host.assign(StepSpec(-0.5, 3))
        assertTrue(result is StepResult.Rejected)
        assertEquals(StepErrorCode.DEPTH_NEGATIVE, (result as StepResult.Rejected).code)
    }

    @Test
    fun `刻深穿背返回超深错误码`() {
        val result = host.assign(StepSpec(5.0, 3))
        assertTrue(result is StepResult.Rejected)
        assertEquals(StepErrorCode.DEPTH_OVERSIZE, (result as StepResult.Rejected).code)
    }

    @Test
    fun `硬度档低于一返回硬度非法`() {
        val result = host.assign(StepSpec(1.0, 0))
        assertTrue(result is StepResult.Rejected)
        assertEquals(StepErrorCode.HARDNESS_INVALID, (result as StepResult.Rejected).code)
    }

    @Test
    fun `硬度档高于五返回硬度非法`() {
        val result = host.assign(StepSpec(1.0, 6))
        assertTrue(result is StepResult.Rejected)
        assertEquals(StepErrorCode.HARDNESS_INVALID, (result as StepResult.Rejected).code)
    }

    @Test
    fun `非边界刻深压界标记为假`() {
        val result = host.assign(StepSpec(1.0, 3))
        assertFalse((result as StepResult.Assigned).assignment.boundaryHit)
    }

    @Test
    fun `同一规格重复判定幂等一致`() {
        val spec = StepSpec(1.35, 4)
        val first = host.assign(spec)
        val second = host.assign(spec)
        assertEquals(first::class, second::class)
        val a = (first as StepResult.Assigned).assignment
        val b = (second as StepResult.Assigned).assignment
        assertEquals(a.stage, b.stage)
        assertEquals(a.stageIndex, b.stageIndex)
        assertEquals(a.depthMm, b.depthMm, 0.0001)
    }

    @Test
    fun `序次与工序枚举声明一致`() {
        val result = host.assign(StepSpec(2.6, 2))
        val a = (result as StepResult.Assigned).assignment
        assertEquals(a.stage.index, a.stageIndex)
        assertEquals(4, a.stageIndex)
    }

    @Test
    fun `拒绝结果字段完整且不抛异常`() {
        val result = host.assign(StepSpec(-1.0, 9))
        assertNotNull(result)
        assertTrue(result is StepResult.Rejected)
        assertFalse(host.isAssigned(result))
    }

    @Test
    fun `空统计计数与哨兵刻深符合约定`() {
        val stats = SealengraveStepStats.Empty
        assertEquals(0, stats.totalAssign)
        assertEquals(0, stats.assignedCount)
        assertTrue(stats.lastDepthMm.isNaN())
        assertEquals(0.0, stats.assignRate(), 0.0001)
        assertTrue(stats.averageDepthMm().isNaN())
    }

    @Test
    fun `统计件累计落阶拒绝与五阶分流`() {
        val ok = host.assign(StepSpec(1.1, 3))
        val bad = host.assign(StepSpec(5.0, 3))
        var stats = SealengraveStepStats.Empty
        stats = SealengraveStepStats.record(stats, ok)
        stats = SealengraveStepStats.record(stats, bad)
        assertEquals(2, stats.totalAssign)
        assertEquals(1, stats.assignedCount)
        assertEquals(1, stats.rejectedCount)
        assertEquals(1, stats.punchCount)
        assertEquals(0.5, stats.assignRate(), 0.0001)
        assertEquals(StepErrorCode.DEPTH_OVERSIZE, stats.lastRejectedCode)
    }

    // 主路径：刻深 2.0 占上限 4.0 的一半，进度比 0.5。
    @Test
    fun `progress is depth over max depth`() {
        assertEquals(0.5, host.progress(2.0), 0.0001)
    }

    // 边界：钤印阶区间下界 2.20、上界 4.0。
    @Test
    fun `impress band spans two twenty to four`() {
        val result = host.assign(StepSpec(3.0, 3))
        val band = (result as StepResult.Assigned).assignment.band
        assertEquals(2.20, band.lowerMm, 0.0001)
        assertEquals(4.0, band.upperMm, 0.0001)
    }
}
