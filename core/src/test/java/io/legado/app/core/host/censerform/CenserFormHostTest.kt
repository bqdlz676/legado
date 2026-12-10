package io.legado.app.core.host.censerform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 炉形口径测试：覆盖正常路径、0/1/极大/NaN 边界、非法入参、幂等与空态统计。
 * 断言以区间与错误码为主，避免把浮点小数位钉死在某一档实现上。
 */
class CenserFormHostTest {

    @Test
    fun `正常输入三项指标均为有限正值`() {
        val host = CenserFormHost()
        val out = host.compute(1000.0, 2.0, 4)
        assertEquals(CenserFormError.OK, out.errorCode)
        assertTrue(out.ventilationRatio > 0.0)
        assertTrue(out.burnSpeedFactor > 0.0)
        assertTrue(out.spreadRadius > 0.0)
    }

    @Test
    fun `孔数增多通风比随之增大`() {
        val host = CenserFormHost()
        val few = host.compute(1000.0, 2.0, 1)
        val many = host.compute(1000.0, 2.0, 8)
        assertTrue(many.ventilationRatio > few.ventilationRatio)
    }

    @Test
    fun `通风极弱时燃速修正被压到下限`() {
        val host = CenserFormHost()
        val out = host.compute(1.0e6, 0.1, 1)
        assertEquals(CenserFormError.OK, out.errorCode)
        assertEquals(CenserFormConst.BURN_MIN, out.burnSpeedFactor, 1.0e-9)
    }

    @Test
    fun `通风极强时燃速修正被顶到上限`() {
        val host = CenserFormHost()
        val out = host.compute(100.0, 4.0, 64)
        assertEquals(CenserFormError.OK, out.errorCode)
        assertEquals(CenserFormConst.BURN_MAX, out.burnSpeedFactor, 1.0e-9)
    }

    @Test
    fun `散香半径不低于最小兜底值`() {
        val host = CenserFormHost()
        val out = host.compute(1.0e6, 0.1, 1)
        assertTrue(out.spreadRadius >= CenserFormConst.RADIUS_FLOOR)
    }

    @Test
    fun `零容积返回容积错误码且不抛异常`() {
        val host = CenserFormHost()
        val out = host.compute(0.0, 2.0, 4)
        assertEquals(CenserFormError.ERR_VOLUME, out.errorCode)
        assertTrue(out.spreadRadius.isFinite())
    }

    @Test
    fun `负容积返回容积错误码`() {
        val host = CenserFormHost()
        val out = host.compute(-50.0, 2.0, 4)
        assertEquals(CenserFormError.ERR_VOLUME, out.errorCode)
    }

    @Test
    fun `NaN 容积返回容积错误码`() {
        val host = CenserFormHost()
        val out = host.compute(Double.NaN, 2.0, 4)
        assertEquals(CenserFormError.ERR_VOLUME, out.errorCode)
    }

    @Test
    fun `无穷容积返回容积错误码`() {
        val host = CenserFormHost()
        val out = host.compute(Double.POSITIVE_INFINITY, 2.0, 4)
        assertEquals(CenserFormError.ERR_VOLUME, out.errorCode)
    }

    @Test
    fun `零孔径返回孔径错误码`() {
        val host = CenserFormHost()
        val out = host.compute(1000.0, 0.0, 4)
        assertEquals(CenserFormError.ERR_DIA, out.errorCode)
    }

    @Test
    fun `负孔径返回孔径错误码`() {
        val host = CenserFormHost()
        val out = host.compute(1000.0, -1.5, 4)
        assertEquals(CenserFormError.ERR_DIA, out.errorCode)
    }

    @Test
    fun `负孔数返回孔数错误码`() {
        val host = CenserFormHost()
        val out = host.compute(1000.0, 2.0, -3)
        assertEquals(CenserFormError.ERR_HOLES, out.errorCode)
    }

    @Test
    fun `几何量级溢出返回溢出错误码且数值有限`() {
        val host = CenserFormHost()
        val out = host.compute(1.0e150, 1.0e150, 2)
        assertEquals(CenserFormError.ERR_OVERFLOW, out.errorCode)
        assertTrue(out.ventilationRatio.isFinite())
        assertTrue(out.spreadRadius.isFinite())
    }

    @Test
    fun `相同输入两次计算结果一致幂等`() {
        val host = CenserFormHost()
        val first = host.compute(320.0, 1.6, 3)
        val second = host.compute(320.0, 1.6, 3)
        assertEquals(first.ventilationRatio, second.ventilationRatio, 1.0e-12)
        assertEquals(first.burnSpeedFactor, second.burnSpeedFactor, 1.0e-12)
        assertEquals(first.spreadRadius, second.spreadRadius, 1.0e-12)
    }

    @Test
    fun `统计累计成功与错误并保留空态全零`() {
        val fresh = CenserFormHost().snapshot()
        assertEquals(0L, fresh.totalCalls)
        assertEquals(0.0, fresh.averageRatio(), 1.0e-12)

        val host = CenserFormHost()
        host.compute(1000.0, 2.0, 4)
        host.compute(0.0, 2.0, 4)
        val stats = host.snapshot()
        assertEquals(2L, stats.totalCalls)
        assertEquals(1L, stats.successCalls)
        assertEquals(1L, stats.errorCalls)
        assertTrue(stats.averageRatio() > 0.0)
        assertTrue(stats.maxRadius > 0.0)
        assertEquals(1L, stats.countOf(CenserFormError.ERR_VOLUME))
    }
}
