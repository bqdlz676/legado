package io.legado.app.core.host.ringcaststep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 铸环分阶 Host 测试（JUnit4）。
 * 覆盖：五阶落阶、四档边界归属（贴边归高阶）、量程边界（0/NaN/极大/极小）、
 * 非法入参、幂等、空态、工序顺序合规。
 */
class RingcastStepHostTest {

    @Test
    fun `低于 B1 落制范阶`() {
        assertEquals(STAGE_MOLD, RingcastStepHost.classify(300.0))
    }

    @Test
    fun `恰在 B1 边界归入化铜阶（左闭右开）`() {
        assertEquals(STAGE_MELT, RingcastStepHost.classify(BOUNDARY_B1))
    }

    @Test
    fun `B1 与 B2 之间落化铜阶`() {
        assertEquals(STAGE_MELT, RingcastStepHost.classify(900.0))
    }

    @Test
    fun `恰在 B2 边界归入浇铸阶`() {
        assertEquals(STAGE_POUR, RingcastStepHost.classify(BOUNDARY_B2))
    }

    @Test
    fun `B2 与 B3 之间落浇铸阶`() {
        assertEquals(STAGE_POUR, RingcastStepHost.classify(1120.0))
    }

    @Test
    fun `恰在 B3 边界归入錾纹阶`() {
        assertEquals(STAGE_CHASE, RingcastStepHost.classify(BOUNDARY_B3))
    }

    @Test
    fun `B3 与 B4 之间落錾纹阶`() {
        assertEquals(STAGE_CHASE, RingcastStepHost.classify(1200.0))
    }

    @Test
    fun `恰在 B4 边界归入上环阶`() {
        assertEquals(STAGE_FIT, RingcastStepHost.classify(BOUNDARY_B4))
    }

    @Test
    fun `高于 B4 落上环阶`() {
        assertEquals(STAGE_FIT, RingcastStepHost.classify(1400.0))
    }

    @Test
    fun `炉温为 NaN 返回 NAN 错误`() {
        val r = RingcastStepHost.evaluate(Double.NaN)
        assertEquals(STEP_ERR_NAN, r.status)
        assertEquals(-1, r.stageCode)
    }

    @Test
    fun `炉温低于量程下限返回 RANGE 错误`() {
        val r = RingcastStepHost.evaluate(-100.0)
        assertEquals(STEP_ERR_RANGE, r.status)
    }

    @Test
    fun `炉温高于量程上限返回 RANGE 错误`() {
        val r = RingcastStepHost.evaluate(1700.0)
        assertEquals(STEP_ERR_RANGE, r.status)
    }

    @Test
    fun `恰在量程下限负五十摄氏度判合法归制范阶`() {
        // 量程校验为 `< TEMP_MIN || > TEMP_MAX` 才判越界，等值端点放行；
        // 手算：-50.0 不小于 -50.0、不大于 1600.0，validate=OK；
        // classify 中 -50.0 < B1(650.0)，落首阶 STAGE_MOLD。
        val r = RingcastStepHost.evaluate(TEMP_MIN)
        assertEquals(STEP_OK, r.status)
        assertEquals(STAGE_MOLD, r.stageCode)
    }

    @Test
    fun `恰在量程上限一千六百摄氏度判合法归上环阶`() {
        // 手算：1600.0 不大于 1600.0，validate=OK；
        // classify 中 1600.0 不小于任一 B1–B4，末段 else 落 STAGE_FIT。
        val r = RingcastStepHost.evaluate(TEMP_MAX)
        assertEquals(STEP_OK, r.status)
        assertEquals(STAGE_FIT, r.stageCode)
    }

    @Test
    fun `五阶名称均不为空`() {
        for (code in listOf(STAGE_MOLD, STAGE_MELT, STAGE_POUR, STAGE_CHASE, STAGE_FIT)) {
            assertTrue(RingcastStepHost.stageName(code).isNotEmpty())
        }
    }

    @Test
    fun `贴边判定在边界容差内为真`() {
        assertTrue(RingcastStepHost.isAtBoundary(BOUNDARY_B2))
        assertTrue(RingcastStepHost.isAtBoundary(BOUNDARY_B2 + 3.0))
        assertFalse(RingcastStepHost.isAtBoundary(900.0))
    }

    @Test
    fun `同一炉温两次落阶一致即幂等`() {
        val a = RingcastStepHost.evaluate(1120.0)
        val b = RingcastStepHost.evaluate(1120.0)
        assertEquals(a.stageCode, b.stageCode)
        assertEquals(a.windowLow, b.windowLow, 1e-9)
        assertEquals(a.deltaToNext, b.deltaToNext, 1e-9)
    }

    @Test
    fun `合法阶距上边界温差为正`() {
        val r = RingcastStepHost.evaluate(1120.0)
        assertTrue(r.deltaToNext > 0.0)
    }

    @Test
    fun `统计层阶别归桶且空批次不出错`() {
        val batch = listOf(
            RingcastStepHost.evaluate(300.0),
            RingcastStepHost.evaluate(900.0),
            RingcastStepHost.evaluate(1120.0),
            RingcastStepHost.evaluate(Double.NaN)
        )
        val stats = RingcastStepStats.summarize(batch)
        assertEquals(4, stats.total)
        assertEquals(3, stats.validCount)
        assertEquals(1, stats.errorCount)
        assertEquals(1, RingcastStepStats.countOf(stats, STAGE_MOLD))
        assertEquals(1, RingcastStepStats.countOf(stats, STAGE_MELT))
        assertEquals(1, RingcastStepStats.countOf(stats, STAGE_POUR))
        val empty = RingcastStepStats.summarize(emptyList())
        assertEquals(0, empty.total)
        assertFalse(RingcastStepStats.allValid(empty))
    }

    @Test
    fun `工序顺序合规：非递减为真，回跳为假`() {
        assertTrue(RingcastStepStats.sequenceCompliant(listOf(0, 1, 2, 3, 4)))
        assertFalse(RingcastStepStats.sequenceCompliant(listOf(0, 2, 1, 3)))
        assertFalse(RingcastStepStats.sequenceCompliant(emptyList()))
    }

    // 手算：贴边判定 `abs(tempC - b) <= BOUNDARY_TOLERANCE(5.0)`，5.0 含边界；
    // B2+5.01 紧邻容差之外，不算贴边。
    @Test
    fun `容差界外第一值五点零一不算贴边`() {
        assertFalse(RingcastStepHost.isAtBoundary(BOUNDARY_B2 + 5.01))
    }

    // 手算：量程判定 `< TEMP_MIN || > TEMP_MAX`，端点 -50.0/1600.0 放行；
    // 紧邻界外 -50.01 低于下限、1600.01 高于上限，均落 STEP_ERR_RANGE。
    @Test
    fun `紧邻量程外第一值判越界`() {
        assertEquals(STEP_ERR_RANGE, RingcastStepHost.evaluate(TEMP_MIN - 0.01).status)
        assertEquals(STEP_ERR_RANGE, RingcastStepHost.evaluate(TEMP_MAX + 0.01).status)
    }

    @Test
    fun `两炉温同阶判定一致`() {
        assertTrue(RingcastStepHost.sameStage(900.0, 1000.0))
        assertFalse(RingcastStepHost.sameStage(600.0, 900.0))
    }
}
