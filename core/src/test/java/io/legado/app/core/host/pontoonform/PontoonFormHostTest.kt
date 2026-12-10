package io.legado.app.core.host.pontoonform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 形制计算宿主测试：覆盖正常路径、边界值（0/1/极大/NaN）、非法入参、幂等与空态。
 * 断言只依赖宿主公开口径，不内部读实现字段。
 */
class PontoonFormHostTest {

    private val host = PontoonFormHost

    @Test
    fun `正常输入返回成功且矢跨比等于拱矢除以跨径`() {
        val result = host.compute(100.0, 20.0, 12.0)
        assertEquals(PontoonFormInput.OK, result.code)
        assertEquals(0.2, result.riseSpanRatio, 1e-9)
    }

    @Test
    fun `拱轴系数落在一到封顶之间`() {
        val result = host.compute(100.0, 20.0, 12.0)
        assertTrue(result.axisFactor >= 1.0)
        assertTrue(result.axisFactor <= 2.2)
    }

    @Test
    fun `正常输入承载能力指数为正`() {
        val result = host.compute(80.0, 16.0, 10.0)
        assertTrue(result.capacityIndex > 0.0)
    }

    @Test
    fun `跨径为 NaN 返回跨径非有限错误码`() {
        val result = host.compute(Double.NaN, 10.0, 10.0)
        assertEquals(PontoonFormInput.ERR_SPAN_NONFINITE, result.code)
    }

    @Test
    fun `跨径为零返回跨径非正错误码`() {
        val result = host.compute(0.0, 10.0, 10.0)
        assertEquals(PontoonFormInput.ERR_SPAN_NONPOSITIVE, result.code)
    }

    @Test
    fun `跨径为负返回跨径非正错误码`() {
        val result = host.compute(-12.0, 10.0, 10.0)
        assertEquals(PontoonFormInput.ERR_SPAN_NONPOSITIVE, result.code)
    }

    @Test
    fun `拱矢为负返回拱矢负错误码`() {
        val result = host.compute(100.0, -3.0, 10.0)
        assertEquals(PontoonFormInput.ERR_RISE_NEGATIVE, result.code)
    }

    @Test
    fun `拱矢为 NaN 返回拱矢非有限错误码`() {
        val result = host.compute(100.0, Double.NaN, 10.0)
        assertEquals(PontoonFormInput.ERR_RISE_NONFINITE, result.code)
    }

    @Test
    fun `桥宽为零返回桥宽非正错误码`() {
        val result = host.compute(100.0, 20.0, 0.0)
        assertEquals(PontoonFormInput.ERR_WIDTH_NONPOSITIVE, result.code)
    }

    @Test
    fun `桥宽为负返回桥宽非正错误码`() {
        val result = host.compute(100.0, 20.0, -6.0)
        assertEquals(PontoonFormInput.ERR_WIDTH_NONPOSITIVE, result.code)
    }

    @Test
    fun `桥宽为 NaN 返回桥宽非有限错误码`() {
        val result = host.compute(100.0, 20.0, Double.NaN)
        assertEquals(PontoonFormInput.ERR_WIDTH_NONFINITE, result.code)
    }

    @Test
    fun `拱矢大于跨径返回越界错误码`() {
        val result = host.compute(20.0, 40.0, 10.0)
        assertEquals(PontoonFormInput.ERR_RISE_EXCEEDS_SPAN, result.code)
    }

    @Test
    fun `矢跨比低于坦拱下限返回过坦错误码`() {
        val result = host.compute(100.0, 0.5, 10.0)
        assertEquals(PontoonFormInput.ERR_FLAT_TOO_LOW, result.code)
    }

    @Test
    fun `矢跨比恰好等于下限判定为成功`() {
        val result = host.compute(100.0, 2.0, 10.0)
        assertEquals(PontoonFormInput.OK, result.code)
        assertEquals(0.02, result.riseSpanRatio, 1e-9)
    }

    @Test
    fun `同批重复计算结果一致满足幂等`() {
        val first = host.compute(90.0, 18.0, 11.0)
        val second = host.compute(90.0, 18.0, 11.0)
        assertEquals(first.code, second.code)
        assertEquals(first.riseSpanRatio, second.riseSpanRatio, 1e-12)
        assertEquals(first.capacityIndex, second.capacityIndex, 1e-12)
    }

    @Test
    fun `极大有限跨径仍可正常计算`() {
        val result = host.compute(1000.0, 100.0, 20.0)
        assertEquals(PontoonFormInput.OK, result.code)
        assertTrue(result.capacityIndex > 0.0)
    }
}
