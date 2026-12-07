package io.legado.app.core.host.saltpanform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 形制模块测试：覆盖正常、边界（0/1/极大/NaN）、非法入参、幂等、空态与汇总口径。
 * 断言只对确定数值下判，哨兵 −1 单独成例，不与正常周期混用。
 */
class SaltpanFormHostTest {

    private val host = SaltpanFormHost()

    @Test
    fun `正常输入单位出盐量为正`() {
        val r = host.compute(SaltpanFormInput(100.0, 0.3, 8.0))
        assertEquals(ERR_OK, r.errorCode)
        assertTrue(r.yieldPerAreaKgPerDay > 0.0)
    }

    @Test
    fun `卤水存量等于面积乘水深`() {
        val r = host.compute(SaltpanFormInput(200.0, 0.25, 6.0))
        assertEquals(50.0, r.brineVolumeM3, 1e-9)
    }

    @Test
    fun `结晶周期随蒸发量增大而减小`() {
        val low = host.compute(SaltpanFormInput(100.0, 0.3, 3.0))
        val high = host.compute(SaltpanFormInput(100.0, 0.3, 12.0))
        assertTrue(high.cycleDays < low.cycleDays)
    }

    @Test
    fun `面积为零返回错误码不抛异常`() {
        val r = host.compute(SaltpanFormInput(0.0, 0.3, 8.0))
        assertEquals(ERR_ZERO_AREA, r.errorCode)
        assertEquals(0.0, r.brineVolumeM3, 1e-9)
    }

    @Test
    fun `负面积返回面积错误码`() {
        val r = host.compute(SaltpanFormInput(-10.0, 0.3, 8.0))
        assertEquals(ERR_AREA, r.errorCode)
    }

    @Test
    fun `负水深返回水深错误码`() {
        val r = host.compute(SaltpanFormInput(100.0, -0.1, 8.0))
        assertEquals(ERR_DEPTH, r.errorCode)
    }

    @Test
    fun `负蒸发量返回蒸发错误码`() {
        val r = host.compute(SaltpanFormInput(100.0, 0.3, -2.0))
        assertEquals(ERR_EVAP, r.errorCode)
    }

    @Test
    fun `NaN 面积返回数值错误码`() {
        val r = host.compute(SaltpanFormInput(Double.NaN, 0.3, 8.0))
        assertEquals(ERR_NUMERIC, r.errorCode)
    }

    @Test
    fun `无穷蒸发量返回数值错误码`() {
        val r = host.compute(SaltpanFormInput(100.0, 0.3, Double.POSITIVE_INFINITY))
        assertEquals(ERR_NUMERIC, r.errorCode)
    }

    @Test
    fun `蒸发量为零周期给哨兵不除零`() {
        val r = host.compute(SaltpanFormInput(100.0, 0.3, 0.0))
        assertEquals(-1.0, r.cycleDays, 1e-9)
    }

    @Test
    fun `水深等于起盐残留深度周期为零`() {
        val r = host.compute(SaltpanFormInput(100.0, HARVEST_RESIDUAL_DEPTH_M, 8.0))
        assertEquals(0.0, r.cycleDays, 1e-9)
    }

    @Test
    fun `边界上限面积判为合法`() {
        val r = host.compute(SaltpanFormInput(AREA_MAX_M2, 0.3, 8.0))
        assertEquals(ERR_OK, r.errorCode)
    }

    @Test
    fun `幂等同输入两次结果字段相等`() {
        val input = SaltpanFormInput(120.0, 0.28, 7.5)
        val a = host.compute(input)
        val b = host.compute(input)
        assertEquals(a.brineVolumeM3, b.brineVolumeM3, 1e-9)
        assertEquals(a.cycleDays, b.cycleDays, 1e-9)
        assertEquals(a.errorCode, b.errorCode)
    }

    @Test
    fun `汇总合法田块出盐总量为正`() {
        val stats = SaltpanFormStats()
        val summary = stats.summarize(
            listOf(
                SaltpanFormInput(100.0, 0.3, 8.0),
                SaltpanFormInput(200.0, 0.2, 6.0)
            )
        )
        assertEquals(2, summary.validCount)
        assertTrue(summary.totalDailyYieldKg > 0.0)
    }

    @Test
    fun `超上限面积返回面积错误码`() {
        val r = host.compute(SaltpanFormInput(AREA_MAX_M2 + 1.0, 0.3, 8.0))
        assertEquals(ERR_AREA, r.errorCode)
    }

    @Test
    fun `汇总对非法条目不计入合法均值`() {
        val stats = SaltpanFormStats()
        val summary = stats.summarize(
            listOf(
                SaltpanFormInput(100.0, 0.3, 8.0),
                SaltpanFormInput(-5.0, 0.3, 8.0),
                SaltpanFormInput(100.0, Double.NaN, 8.0)
            )
        )
        assertEquals(3, summary.fieldCount)
        assertEquals(1, summary.validCount)
        assertEquals(2, summary.invalidCount)
    }
}
