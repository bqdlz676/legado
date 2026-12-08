package io.legado.app.core.host.camdrivestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 抬锤分阶测试：正例 / 边界等值归属 / 非法入参 / 空态 / 幂等五类齐。
 * 边界口径：恰在边界值归高阶，测试逐点钉死。
 */
class CamDriveStepHostTest {

    private val host = CamDriveStepHost()

    private fun ready(state: CamDriveStepState): CamDriveStepState.Ready =
        state as CamDriveStepState.Ready

    private fun invalid(state: CamDriveStepState): CamDriveStepState.Invalid =
        state as CamDriveStepState.Invalid

    @Test
    fun `零角度归引水阶`() {
        assertEquals(CamDriveStep.INTAKE, ready(host.classify(0.0)).step)
    }

    @Test
    fun `边界内近下限仍归引水`() {
        assertEquals(CamDriveStep.INTAKE, ready(host.classify(14.9)).step)
    }

    @Test
    fun `恰十五度归高阶冲轮`() {
        assertEquals(CamDriveStep.WHEEL, ready(host.classify(15.0)).step)
    }

    @Test
    fun `二十九点九度仍归冲轮`() {
        assertEquals(CamDriveStep.WHEEL, ready(host.classify(29.9)).step)
    }

    @Test
    fun `恰三十度归高阶抬杆`() {
        assertEquals(CamDriveStep.LIFT, ready(host.classify(30.0)).step)
    }

    @Test
    fun `四十四点九度仍归抬杆`() {
        assertEquals(CamDriveStep.LIFT, ready(host.classify(44.9)).step)
    }

    @Test
    fun `恰四十五度归高阶落锤`() {
        assertEquals(CamDriveStep.FALL, ready(host.classify(45.0)).step)
    }

    @Test
    fun `五十九点九度仍归落锤`() {
        assertEquals(CamDriveStep.FALL, ready(host.classify(59.9)).step)
    }

    @Test
    fun `恰六十度归高阶起碓`() {
        assertEquals(CamDriveStep.RESET, ready(host.classify(60.0)).step)
    }

    @Test
    fun `七十五度归起碓`() {
        assertEquals(CamDriveStep.RESET, ready(host.classify(75.0)).step)
    }

    @Test
    fun `负角判非法`() {
        assertEquals(CamDriveStepCode.NEGATIVE, invalid(host.classify(-1.0)).code)
    }

    @Test
    fun `NaN 判非有限`() {
        assertEquals(CamDriveStepCode.NOT_FINITE, invalid(host.classify(Double.NaN)).code)
    }

    @Test
    fun `正无穷判超上限`() {
        // NOT_FINITE 口径含 NaN 或无穷（CamDriveStepModel:108），classify 先拦 !isFinite（Host:17-18）
        assertEquals(CamDriveStepCode.NOT_FINITE, invalid(host.classify(Double.POSITIVE_INFINITY)).code)
    }

    @Test
    fun `超九十度判超上限`() {
        assertEquals(CamDriveStepCode.OVER_MAX, invalid(host.classify(91.0)).code)
    }

    @Test
    fun `无参落 Empty 态`() {
        assertTrue(host.classify() is CamDriveStepState.Empty)
    }

    @Test
    fun `同角度两次分阶幂等`() {
        val first = ready(host.classify(33.0)).step
        val second = ready(host.classify(33.0)).step
        assertEquals(first, second)
    }

    @Test
    fun `五阶阶序单调递增`() {
        val steps = CamDriveStep.values()
        for (i in 1 until steps.size) {
            assertTrue(steps[i].index > steps[i - 1].index)
        }
    }

    @Test
    fun `窗口描述为左闭右开`() {
        assertEquals("[15.0°, 30.0°)", host.windowTextOf(CamDriveStep.WHEEL))
    }
}
