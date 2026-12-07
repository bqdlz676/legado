package io.legado.app.core.host.plowform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * 犁具器形成算测试：覆盖正常成算、量程边界、非法入参、幂等与空态汇总。
 * 断言只依赖模型内写死的量程与错误码，不引用平台类库。
 */
class PlowFormHostTest {

    private val host = PlowFormHost()
    private val stats = PlowFormStats()

    @Test
    fun `正常器形三项指标均为正`() {
        val result = host.evaluate(PlowFormInput(800.0, 60.0, 30.0))
        assertTrue(result.isOk())
        assertTrue(result.depthMm > 0.0)
        assertTrue(result.resistanceCoef > 0.0)
        assertTrue(result.wearRate > 0.0)
    }

    @Test
    fun `切入深度不超过刃长六成封顶`() {
        val result = host.evaluate(PlowFormInput(200.0, 180.0, 80.0))
        assertTrue(result.depthMm <= 200.0 * 0.6 + 1.0e-9)
    }

    @Test
    fun `阻力系数随刃角增大而升高`() {
        val shallow = host.evaluate(PlowFormInput(800.0, 60.0, 15.0))
        val blunt = host.evaluate(PlowFormInput(800.0, 60.0, 60.0))
        assertTrue(blunt.resistanceCoef > shallow.resistanceCoef)
    }

    @Test
    fun `磨损率夹在上下限之间`() {
        val result = host.evaluate(PlowFormInput(800.0, 60.0, 30.0))
        assertTrue(result.wearRate >= 0.01)
        assertTrue(result.wearRate <= 1.0)
    }

    @Test
    fun `刃长 NaN 返回非有限值错误码`() {
        val result = host.evaluate(PlowFormInput(Double.NaN, 60.0, 30.0))
        assertEquals(PlowFormError.ERR_LENGTH_NAN, result.errorCode)
    }

    @Test
    fun `刃长为零返回非正错误码`() {
        val result = host.evaluate(PlowFormInput(0.0, 60.0, 30.0))
        assertEquals(PlowFormError.ERR_LENGTH_NON_POS, result.errorCode)
    }

    @Test
    fun `刃长为负返回非正错误码`() {
        val result = host.evaluate(PlowFormInput(-12.0, 60.0, 30.0))
        assertEquals(PlowFormError.ERR_LENGTH_NON_POS, result.errorCode)
    }

    @Test
    fun `刃长超上限返回越界错误码`() {
        val result = host.evaluate(PlowFormInput(20000.0, 60.0, 30.0))
        assertEquals(PlowFormError.ERR_LENGTH_OVER, result.errorCode)
    }

    @Test
    fun `刃宽 NaN 返回非有限值错误码`() {
        val result = host.evaluate(PlowFormInput(800.0, Double.NaN, 30.0))
        assertEquals(PlowFormError.ERR_WIDTH_NAN, result.errorCode)
    }

    @Test
    fun `刃宽为负返回非正错误码`() {
        val result = host.evaluate(PlowFormInput(800.0, -4.0, 30.0))
        assertEquals(PlowFormError.ERR_WIDTH_NON_POS, result.errorCode)
    }

    @Test
    fun `刃宽超上限返回越界错误码`() {
        val result = host.evaluate(PlowFormInput(800.0, 20000.0, 30.0))
        assertEquals(PlowFormError.ERR_WIDTH_OVER, result.errorCode)
    }

    @Test
    fun `刃角为零返回非正错误码`() {
        val result = host.evaluate(PlowFormInput(800.0, 60.0, 0.0))
        assertEquals(PlowFormError.ERR_ANGLE_NON_POS, result.errorCode)
    }

    @Test
    fun `刃角超过直角返回越界错误码`() {
        val result = host.evaluate(PlowFormInput(800.0, 60.0, 120.0))
        assertEquals(PlowFormError.ERR_ANGLE_OVER, result.errorCode)
    }

    @Test
    fun `刃角 NaN 返回非有限值错误码`() {
        val result = host.evaluate(PlowFormInput(800.0, 60.0, Double.NaN))
        assertEquals(PlowFormError.ERR_ANGLE_NAN, result.errorCode)
    }

    @Test
    fun `同一入参两次成算结果一致（幂等）`() {
        val input = PlowFormInput(800.0, 60.0, 30.0)
        val first = host.evaluate(input)
        val second = host.evaluate(input)
        assertEquals(first.depthMm, second.depthMm, 1.0e-9)
        assertEquals(first.resistanceCoef, second.resistanceCoef, 1.0e-9)
        assertEquals(first.wearRate, second.wearRate, 1.0e-9)
    }

    @Test
    fun `失实结果为非空零值占位`() {
        val result = host.evaluate(PlowFormInput(-1.0, 60.0, 30.0))
        assertNotNull(result)
        assertEquals(0.0, result.depthMm, 1.0e-9)
        assertEquals(0.0, result.resistanceCoef, 1.0e-9)
        assertEquals(0.0, result.wearRate, 1.0e-9)
    }

    @Test
    fun `空清单汇总返回零值确定对象`() {
        val summary = stats.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0, summary.valid)
        assertEquals(0.0, summary.avgDepthMm, 1.0e-9)
        assertTrue(summary.errorBreakdown.isEmpty())
    }

    @Test
    fun `空清单成功率为零`() {
        assertEquals(0.0, stats.successRate(emptyList()), 1.0e-9)
    }
}
