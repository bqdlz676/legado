package io.legado.app.core.host.candlestickform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 烛台形制推算测试。
 * 覆盖：正常推算、边界（0/贴零/极大/NaN/无穷）、非法入参、幂等、空态汇总、稳定角趋势。
 */
class CandlestickformHostTest {

    private val host = CandlestickformHost()
    private val stats = CandlestickformStats()

    @Test
    fun `正常尺寸推算有效`() {
        val r = host.evaluate(60.0, 150.0, 16.0)
        assertEquals(FormCode.OK, r.code)
        assertTrue(r.valid)
        assertTrue(r.cgHeight > 0.0)
        assertTrue(r.stabilityAngleDeg > 0.0)
        assertTrue(r.candleDiamMax > 0.0)
    }

    @Test
    fun `重心高度高于底盘厚度一半`() {
        val r = host.evaluate(60.0, 150.0, 16.0)
        assertTrue(r.cgHeight > 60.0 * FormLimit.BASE_THICK_RATIO / 2.0)
    }

    @Test
    fun `稳定角落在零到九十度之间`() {
        val r = host.evaluate(60.0, 150.0, 16.0)
        assertTrue(r.stabilityAngleDeg > 0.0)
        assertTrue(r.stabilityAngleDeg < 90.0)
    }

    @Test
    fun `套接约束先触发时蜡烛上限扣两侧间隙`() {
        // 插座很小、底盘很大：上限由套接约束决定，即孔径减两侧间隙。
        val r = host.evaluate(120.0, 150.0, 10.0)
        assertEquals(10.0 - 2.0 * FormLimit.SOCKET_CLEARANCE, r.candleDiamMax, 1.0e-6)
    }

    @Test
    fun `稳定约束先触发时蜡烛上限按底盘比例`() {
        // 底盘很小、插座宽松：上限由稳定比例决定。
        val r = host.evaluate(20.0, 150.0, 30.0)
        assertEquals(20.0 * FormLimit.CANDLE_STABLE_RATIO, r.candleDiamMax, 1.0e-6)
    }

    @Test
    fun `座盘径为零判底盘错误`() {
        val r = host.evaluate(0.0, 150.0, 16.0)
        assertEquals(FormCode.ERR_BASE, r.code)
        assertTrue(!r.valid)
    }

    @Test
    fun `立杆高为负判立杆错误`() {
        val r = host.evaluate(60.0, -10.0, 16.0)
        assertEquals(FormCode.ERR_SHAFT, r.code)
    }

    @Test
    fun `插座径为零判插座错误`() {
        val r = host.evaluate(60.0, 150.0, 0.0)
        assertEquals(FormCode.ERR_SOCKET, r.code)
    }

    @Test
    fun `全 NaN 入参判非有限错误`() {
        val r = host.evaluate(Double.NaN, Double.NaN, Double.NaN)
        assertEquals(FormCode.ERR_NAN, r.code)
    }

    @Test
    fun `含无穷大入参判非有限错误`() {
        val r = host.evaluate(60.0, Double.POSITIVE_INFINITY, 16.0)
        assertEquals(FormCode.ERR_NAN, r.code)
    }

    @Test
    fun `座盘超上限判极巨错误`() {
        val r = host.evaluate(600.0, 150.0, 16.0)
        assertEquals(FormCode.ERR_OVERSIZE, r.code)
    }

    @Test
    fun `立杆超上限判极巨错误`() {
        val r = host.evaluate(60.0, 900.0, 16.0)
        assertEquals(FormCode.ERR_OVERSIZE, r.code)
    }

    @Test
    fun `插座超上限判极巨错误`() {
        val r = host.evaluate(60.0, 150.0, 160.0)
        assertEquals(FormCode.ERR_OVERSIZE, r.code)
    }

    @Test
    fun `贴零尺寸按非正处理不除零`() {
        val r = host.evaluate(FormLimit.EPS / 2.0, 150.0, 16.0)
        assertEquals(FormCode.ERR_BASE, r.code)
    }

    @Test
    fun `插座扣减间隙后贴零判插座错误`() {
        val r = host.evaluate(60.0, 150.0, FormLimit.SOCKET_CLEARANCE)
        assertEquals(FormCode.ERR_SOCKET, r.code)
    }

    @Test
    fun `同入参两次推算结果一致幂等`() {
        val first = host.evaluate(60.0, 150.0, 16.0)
        val second = host.evaluate(60.0, 150.0, 16.0)
        assertEquals(first, second)
    }

    @Test
    fun `杆越高稳定角越窄`() {
        val short = host.evaluate(60.0, 80.0, 16.0)
        val tall = host.evaluate(60.0, 240.0, 16.0)
        assertTrue(tall.stabilityAngleDeg < short.stabilityAngleDeg)
    }

    @Test
    fun `空列表汇总返回全零确定对象`() {
        val s = stats.summarize(emptyList())
        assertEquals(0, s.total)
        assertEquals(0, s.validCount)
        assertEquals(0, s.invalidCount)
        assertEquals(0.0, s.avgCgHeight, 1.0e-6)
        assertEquals(0.0, s.minStabilityAngleDeg, 1.0e-6)
        assertTrue(s.invalidByCode.isEmpty())
    }

    @Test
    fun `混合记录按有效与非法分别计数`() {
        val list = listOf(
            host.evaluate(60.0, 150.0, 16.0),
            host.evaluate(0.0, 150.0, 16.0),
            host.evaluate(60.0, -5.0, 16.0)
        )
        val s = stats.summarize(list)
        assertEquals(3, s.total)
        assertEquals(1, s.validCount)
        assertEquals(2, s.invalidCount)
        assertEquals(1, s.invalidByCode[FormCode.ERR_BASE])
        assertEquals(1, s.invalidByCode[FormCode.ERR_SHAFT])
    }

    @Test
    fun `汇总最窄稳定角取整批最小值`() {
        val list = listOf(
            host.evaluate(60.0, 80.0, 16.0),
            host.evaluate(60.0, 240.0, 16.0)
        )
        val s = stats.summarize(list)
        val expected = list.minOf { it.stabilityAngleDeg }
        assertEquals(expected, s.minStabilityAngleDeg, 1.0e-6)
    }
}
