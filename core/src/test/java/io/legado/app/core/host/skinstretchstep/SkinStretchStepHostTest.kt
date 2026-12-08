package io.legado.app.core.host.skinstretchstep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 分阶宿主测试：五阶正例、四档边界归属、0/极大/NaN/负值边界、非法入参、幂等、空态逐类覆盖。
 * 边界归属断言逐档写死：恰在边界值归高阶。
 */
class SkinStretchStepHostTest {

    private val nowMs = 1_733_680_000_000L

    private fun host() = SkinStretchStepHost()

    private fun judge(t: Double, hideId: String = "hide-01") =
        host().judge(StretchSpec(t, hideId), nowMs)

    @Test
    fun `低张力落选皮阶`() {
        val state = judge(50.0)
        assertEquals(StretchStage.PICK_HIDE, (state as StretchState.Ready).result.stage)
    }

    @Test
    fun `浸软区间落浸软阶`() {
        val state = judge(200.0)
        assertEquals(StretchStage.SOAK, (state as StretchState.Ready).result.stage)
    }

    @Test
    fun `上绷区间落上绷阶`() {
        val state = judge(400.0)
        assertEquals(StretchStage.STRETCH, (state as StretchState.Ready).result.stage)
    }

    @Test
    fun `踩鼓区间落踩鼓阶`() {
        val state = judge(600.0)
        assertEquals(StretchStage.TAMP, (state as StretchState.Ready).result.stage)
    }

    @Test
    fun `超出踩鼓区间落钉边阶`() {
        val state = judge(900.0)
        assertEquals(StretchStage.EDGE_NAIL, (state as StretchState.Ready).result.stage)
    }

    @Test
    fun `恰在 B1 边界归高阶浸软`() {
        val state = judge(StretchBoundary.B1)
        val result = (state as StretchState.Ready).result
        assertEquals(StretchStage.SOAK, result.stage)
        assertTrue(result.onBoundary)
    }

    @Test
    fun `恰在 B2 边界归高阶上绷`() {
        val state = judge(StretchBoundary.B2)
        val result = (state as StretchState.Ready).result
        assertEquals(StretchStage.STRETCH, result.stage)
        assertTrue(result.onBoundary)
    }

    @Test
    fun `恰在 B3 边界归高阶踩鼓`() {
        val state = judge(StretchBoundary.B3)
        val result = (state as StretchState.Ready).result
        assertEquals(StretchStage.TAMP, result.stage)
        assertTrue(result.onBoundary)
    }

    @Test
    fun `恰在 B4 边界归高阶钉边`() {
        val state = judge(StretchBoundary.B4)
        val result = (state as StretchState.Ready).result
        assertEquals(StretchStage.EDGE_NAIL, result.stage)
        assertTrue(result.onBoundary)
    }

    @Test
    fun `NaN 张力落非有限错误码`() {
        val state = judge(Double.NaN)
        assertEquals(StepErrorCode.NOT_FINITE, (state as StretchState.Failed).code)
    }

    @Test
    fun `负张力落负值错误码`() {
        val state = judge(-10.0)
        assertEquals(StepErrorCode.NEGATIVE, (state as StretchState.Failed).code)
    }

    @Test
    fun `零张力落选皮阶`() {
        val state = judge(0.0)
        assertEquals(StretchStage.PICK_HIDE, (state as StretchState.Ready).result.stage)
    }

    @Test
    fun `极大合法张力落钉边阶且有限`() {
        val state = judge(999_999.0)
        val result = (state as StretchState.Ready).result
        assertEquals(StretchStage.EDGE_NAIL, result.stage)
        assertTrue(result.tensionLevel.isFinite())
    }

    @Test
    fun `同一规格两次判定同阶幂等`() {
        val h = host()
        val spec = StretchSpec(400.0, "hide-07")
        val first = (h.judge(spec, nowMs) as StretchState.Ready).result.stage
        val second = (h.judge(spec, nowMs) as StretchState.Ready).result.stage
        assertEquals(first, second)
    }

    @Test
    fun `初始统计为空态`() {
        assertEquals(SkinStretchStepStats.Empty, host().snapshot())
    }

    @Test
    fun `皮号缺注记落 Degraded 仍保留落阶结果`() {
        val state = judge(400.0, hideId = "")
        assertTrue(state is StretchState.Degraded)
    }

    @Test
    fun `非边界值 onBoundary 为假`() {
        val state = judge(200.0)
        assertFalse((state as StretchState.Ready).result.onBoundary)
    }
}
