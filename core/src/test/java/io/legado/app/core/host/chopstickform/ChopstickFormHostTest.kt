package io.legado.app.core.host.chopstickform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 筷身形制注记单测。
 * 覆盖：正常推算、边界（0/1/极大/NaN）、非法入参、幂等、空态、良率汇总。
 */
class ChopstickFormHostTest {

    private val normal = ChopstickFormInput(220.0, 5.0, 2.5)

    @Test
    fun `正常参数握持区为筷长三成`() {
        val r = ChopstickFormHost.evaluate(normal)
        assertEquals(FormCode.OK, r.code)
        assertEquals(66.0, r.gripLengthMm, 1e-9)
    }

    @Test
    fun `正常单双耗料均为正且双根为单根两倍`() {
        val r = ChopstickFormHost.evaluate(normal)
        assertTrue(r.singleVolumeMm3 > 0.0)
        assertEquals(r.singleVolumeMm3 * 2.0, r.pairVolumeMm3, 1e-9)
    }

    @Test
    fun `递减率落在零到一之间`() {
        val r = ChopstickFormHost.evaluate(normal)
        assertTrue(r.taperRate in 0.0..1.0)
    }

    @Test
    fun `头尾径相等时递减率为零`() {
        val r = ChopstickFormHost.evaluate(220.0, 5.0, 5.0)
        assertEquals(FormCode.OK, r.code)
        assertEquals(0.0, r.taperRate, 1e-9)
    }

    @Test
    fun `长度低于下限报错`() {
        val r = ChopstickFormHost.evaluate(100.0, 5.0, 2.5)
        assertEquals(FormCode.ERR_LENGTH, r.code)
    }

    @Test
    fun `长度高于上限报错`() {
        val r = ChopstickFormHost.evaluate(400.0, 5.0, 2.5)
        assertEquals(FormCode.ERR_LENGTH, r.code)
    }

    @Test
    fun `头径越界报错`() {
        val r = ChopstickFormHost.evaluate(220.0, 20.0, 2.5)
        assertEquals(FormCode.ERR_HEAD, r.code)
    }

    @Test
    fun `尾径大于头径报错`() {
        val r = ChopstickFormHost.evaluate(220.0, 3.0, 4.0)
        assertEquals(FormCode.ERR_TAIL, r.code)
    }

    @Test
    fun `零头径不报除零返回错误码`() {
        val r = ChopstickFormHost.evaluate(220.0, 0.0, 0.0)
        assertTrue(r.code != FormCode.OK)
        assertTrue(r.singleVolumeMm3 == 0.0)
        assertTrue(r.taperRate == 0.0)
    }

    @Test
    fun `NaN 入参返回错误码不抛异常`() {
        val r = ChopstickFormHost.evaluate(Double.NaN, 5.0, 2.5)
        assertEquals(FormCode.ERR_NAN, r.code)
    }

    @Test
    fun `极大数值入参被区间拦截`() {
        val r = ChopstickFormHost.evaluate(1e12, 1e12, 1e12)
        assertTrue(r.code != FormCode.OK)
    }

    @Test
    fun `负长度报错`() {
        val r = ChopstickFormHost.evaluate(-20.0, 5.0, 2.5)
        assertEquals(FormCode.ERR_LENGTH, r.code)
    }

    @Test
    fun `同一入参两次结果一致幂等`() {
        val first = ChopstickFormHost.evaluate(normal)
        val second = ChopstickFormHost.evaluate(normal)
        assertEquals(first, second)
    }

    @Test
    fun `空列表汇总返回零值不抛异常`() {
        val s = ChopstickFormStats.summarize(emptyList())
        assertEquals(0, s.validCount)
        assertEquals(0.0, s.avgGripLengthMm, 1e-9)
        assertEquals(0.0, s.totalPairVolumeMm3, 1e-9)
    }

    @Test
    fun `汇总只计入有效件均值与极值`() {
        val ok = ChopstickFormHost.evaluate(normal)
        val bad = ChopstickFormHost.evaluate(0.0, 0.0, 0.0)
        val s = ChopstickFormStats.summarize(listOf(ok, bad))
        assertEquals(1, s.validCount)
        assertEquals(1, s.invalidCount)
        assertEquals(ok.gripLengthMm, s.avgGripLengthMm, 1e-9)
        assertEquals(ok.taperRate, s.minTaperRate, 1e-9)
        assertEquals(ok.taperRate, s.maxTaperRate, 1e-9)
    }

    @Test
    fun `良率为空批时为零不除零`() {
        val s = ChopstickFormStats.summarize(emptyList())
        assertEquals(0.0, ChopstickFormStats.yield(s), 1e-9)
    }
}
