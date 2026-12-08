package io.legado.app.core.host.brickcarveform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 砖坯形制包测试：正例 / 边界（0、1、极小、NaN、无穷）/ 非法入参 / 幂等 / 空态齐套。
 * 只断言状态类型与确定数值，不依赖系统钟或随机数。
 */
class BrickcarveFormHostTest {

    private fun spec(w: Double, h: Double, t: Double, d: Double) =
        BrickcarveFormSpec(w, h, t, d)

    @Test
    fun `正常双砖折算 砖数与拼缝数正确`() {
        val host = BrickcarveFormHost()
        val state = host.compute(spec(48.0, 24.0, 4.0, 0.5))
        assertTrue(state is BrickcarveFormState.Ready)
        val result = (state as BrickcarveFormState.Ready).result
        assertEquals(4, result.brickCount)
        assertEquals(2, result.layout.jointCount)
        assertEquals(2304.0, result.carvableVolumeCm3, 1e-6)
    }

    @Test
    fun `素面密度为零 剔料量记零`() {
        val host = BrickcarveFormHost()
        val state = host.compute(spec(24.0, 12.0, 4.0, 0.0))
        val result = (state as BrickcarveFormState.Ready).result
        assertEquals(0.0, result.carvableVolumeCm3, 1e-6)
        assertEquals(1, result.brickCount)
    }

    @Test
    fun `满幅密度为一 剔料量等于全体积`() {
        val host = BrickcarveFormHost()
        val state = host.compute(spec(24.0, 12.0, 4.0, 1.0))
        val result = (state as BrickcarveFormState.Ready).result
        assertEquals(1152.0, result.carvableVolumeCm3, 1e-6)
    }

    @Test
    fun `单件小砖 拼缝数为零`() {
        val host = BrickcarveFormHost()
        val state = host.compute(spec(12.0, 10.0, 3.0, 0.4))
        val result = (state as BrickcarveFormState.Ready).result
        assertEquals(1, result.brickCount)
        assertEquals(0, result.layout.jointCount)
        assertEquals(144.0, result.carvableVolumeCm3, 1e-6)
    }

    @Test
    fun `宽度取下限附近正值仍算合法`() {
        val host = BrickcarveFormHost()
        val state = host.compute(spec(0.6, 12.0, 4.0, 0.2))
        assertTrue(state is BrickcarveFormState.Ready)
    }

    @Test
    fun `宽度低于成坯下限返回不足错误`() {
        val host = BrickcarveFormHost()
        val state = host.compute(spec(0.1, 12.0, 4.0, 0.2))
        assertEquals(
            BRICKCARVE_FORM_ERR_UNDERSIZE,
            (state as BrickcarveFormState.Invalid).errorCode
        )
    }

    @Test
    fun `宽度超出装坯上限返回超限错误`() {
        val host = BrickcarveFormHost()
        val state = host.compute(spec(600.0, 12.0, 4.0, 0.2))
        assertEquals(
            BRICKCARVE_FORM_ERR_OVERSIZE,
            (state as BrickcarveFormState.Invalid).errorCode
        )
    }

    @Test
    fun `宽度为零 返回宽度非法`() {
        val host = BrickcarveFormHost()
        val state = host.compute(spec(0.0, 12.0, 4.0, 0.2))
        assertTrue(state is BrickcarveFormState.Invalid)
        assertEquals(
            BRICKCARVE_FORM_ERR_WIDTH_NONPOSITIVE,
            (state as BrickcarveFormState.Invalid).errorCode
        )
    }

    @Test
    fun `高度为零 返回高度非法`() {
        val host = BrickcarveFormHost()
        val state = host.compute(spec(24.0, 0.0, 4.0, 0.2))
        assertEquals(
            BRICKCARVE_FORM_ERR_HEIGHT_NONPOSITIVE,
            (state as BrickcarveFormState.Invalid).errorCode
        )
    }

    @Test
    fun `坯厚为零 返回厚度非法`() {
        val host = BrickcarveFormHost()
        val state = host.compute(spec(24.0, 12.0, 0.0, 0.2))
        assertEquals(
            BRICKCARVE_FORM_ERR_THICKNESS_NONPOSITIVE,
            (state as BrickcarveFormState.Invalid).errorCode
        )
    }

    @Test
    fun `密度为负 返回密度非法`() {
        val host = BrickcarveFormHost()
        val state = host.compute(spec(24.0, 12.0, 4.0, -0.1))
        assertEquals(
            BRICKCARVE_FORM_ERR_DENSITY_OUT_OF_RANGE,
            (state as BrickcarveFormState.Invalid).errorCode
        )
    }

    @Test
    fun `密度超过一 返回密度非法`() {
        val host = BrickcarveFormHost()
        val state = host.compute(spec(24.0, 12.0, 4.0, 1.5))
        assertEquals(
            BRICKCARVE_FORM_ERR_DENSITY_OUT_OF_RANGE,
            (state as BrickcarveFormState.Invalid).errorCode
        )
    }

    @Test
    fun `密度为 NaN 归非数值错误`() {
        val host = BrickcarveFormHost()
        val state = host.compute(spec(24.0, 12.0, 4.0, Double.NaN))
        assertEquals(
            BRICKCARVE_FORM_ERR_NAN,
            (state as BrickcarveFormState.Invalid).errorCode
        )
    }

    @Test
    fun `宽度为 NaN 归非数值错误`() {
        val host = BrickcarveFormHost()
        val state = host.compute(spec(Double.NaN, 12.0, 4.0, 0.2))
        assertEquals(BRICKCARVE_FORM_ERR_NAN, (state as BrickcarveFormState.Invalid).errorCode)
    }

    @Test
    fun `宽度为无穷大 归无穷错误`() {
        val host = BrickcarveFormHost()
        val state = host.compute(spec(Double.POSITIVE_INFINITY, 12.0, 4.0, 0.2))
        assertEquals(
            BRICKCARVE_FORM_ERR_INFINITE,
            (state as BrickcarveFormState.Invalid).errorCode
        )
    }

    @Test
    fun `同规格两次折算结果一致 幂等`() {
        val host = BrickcarveFormHost()
        val first = host.compute(spec(36.0, 18.0, 4.0, 0.6))
        val second = host.compute(spec(36.0, 18.0, 4.0, 0.6))
        val a = (first as BrickcarveFormState.Ready).result
        val b = (second as BrickcarveFormState.Ready).result
        assertEquals(a.brickCount, b.brickCount)
        assertEquals(a.layout.jointCount, b.layout.jointCount)
        assertEquals(a.carvableVolumeCm3, b.carvableVolumeCm3, 1e-6)
    }

    @Test
    fun `新建宿主初始为空态非法 不抛异常`() {
        val host = BrickcarveFormHost()
        assertTrue(host.state() is BrickcarveFormState.Invalid)
        assertFalse(host.state() is BrickcarveFormState.Ready)
    }

    @Test
    fun `复位后回到初始非法态`() {
        val host = BrickcarveFormHost()
        host.compute(spec(24.0, 12.0, 4.0, 0.5))
        host.reset()
        assertTrue(host.state() is BrickcarveFormState.Invalid)
        assertEquals(0, host.readyCallCount())
        assertEquals(0, host.invalidCallCount())
    }

    @Test
    fun `非法调用累计计入 invalid 计数`() {
        val host = BrickcarveFormHost()
        host.compute(spec(0.0, 12.0, 4.0, 0.2))
        host.compute(spec(24.0, 0.0, 4.0, 0.2))
        assertEquals(0, host.readyCallCount())
        assertEquals(2, host.invalidCallCount())
    }

    @Test
    fun `统计空态字段全零`() {
        val empty = BrickcarveFormStats.Empty
        assertEquals(0, empty.brickCount)
        assertEquals(0, empty.jointCount)
        assertEquals(0.0, empty.carvableVolumeCm3, 1e-6)
        assertEquals(0, empty.readyCalls)
        assertEquals(0, empty.invalidCalls)
    }

    @Test
    fun `lower and upper bound endpoints stay legal`() {
        val host = BrickcarveFormHost()
        val low = host.compute(spec(0.5, 0.5, 0.5, 0.5))
        assertTrue(low is BrickcarveFormState.Ready)
        val high = host.compute(spec(500.0, 500.0, 50.0, 0.5))
        assertTrue(high is BrickcarveFormState.Ready)
    }

    @Test
    fun `legal spec predicate and current readbacks settle`() {
        val host = BrickcarveFormHost()
        assertTrue(host.isLegalSpec(spec(24.0, 12.0, 4.0, 0.5)))
        assertFalse(host.isLegalSpec(spec(0.0, 12.0, 4.0, 0.5)))
        host.compute(spec(24.0, 12.0, 4.0, 0.5))
        assertEquals(288.0, host.currentFaceArea(), 1e-6)
        assertEquals(1152.0, host.currentRawVolume(), 1e-6)
        assertEquals(1, host.currentColCount())
        assertEquals(1, host.currentRowCount())
    }
}
