package io.legado.app.core.host.tofublockform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TofublockHostTest —— 形制包验收。
 * 覆盖：正常推算、边界（0/1/4/极大/NaN）、非法入参、幂等、空态、边界归属。
 */
class TofublockHostTest {

    private val host = TofublockHost()
    private val stats = TofublockStats()

    @Test
    fun `正常入参形制成立`() {
        val r = host.resolve(10.0, 2.2, 0.55)
        assertTrue(r.isValid)
        assertEquals(10.0, r.dryBeanKg, 1e-9)
    }

    @Test
    fun `湿豆重等于干豆乘浸泡倍数`() {
        val r = host.resolve(10.0, 2.2, 0.55)
        assertEquals(22.0, r.wetBeanKg, 1e-9)
    }

    @Test
    fun `豆浆量等于湿豆乘出浆倍数`() {
        val r = host.resolve(10.0, 2.0, 0.55)
        assertEquals(20.0 * TofublockConst.MILK_PER_WET, r.soyMilkKg, 1e-9)
    }

    @Test
    fun `豆渣量等于湿豆乘豆渣占比`() {
        val r = host.resolve(10.0, 2.0, 0.55)
        assertEquals(20.0 * TofublockConst.OKARA_RATIO, r.okaraKg, 1e-9)
    }

    @Test
    fun `干豆重为零按合法空批处理`() {
        val r = host.resolve(0.0, 2.0, 0.55)
        assertTrue(r.isValid)
        assertEquals(0.0, r.wetBeanKg, 1e-9)
    }

    @Test
    fun `浸泡倍数下限一归属合法`() {
        val r = host.resolve(5.0, TofublockConst.RATIO_MIN, 0.5)
        assertTrue(r.isValid)
    }

    @Test
    fun `浸泡倍数上限四归属合法`() {
        val r = host.resolve(5.0, TofublockConst.RATIO_MAX, 0.5)
        assertTrue(r.isValid)
    }

    @Test
    fun `浸泡倍数低于一下限判越界`() {
        val r = host.resolve(5.0, 0.9, 0.5)
        assertFalse(r.isValid)
        assertEquals(TofublockCode.RATIO_OUT, r.errorCode)
    }

    @Test
    fun `浸泡倍数高于四上限判越界`() {
        val r = host.resolve(5.0, 4.1, 0.5)
        assertFalse(r.isValid)
        assertEquals(TofublockCode.RATIO_OUT, r.errorCode)
    }

    @Test
    fun `浸泡倍数为零判非正`() {
        val r = host.resolve(5.0, 0.0, 0.5)
        assertFalse(r.isValid)
        assertEquals(TofublockCode.RATIO_NONPOS, r.errorCode)
    }

    @Test
    fun `浸泡倍数为负判非正`() {
        val r = host.resolve(5.0, -1.0, 0.5)
        assertFalse(r.isValid)
        assertEquals(TofublockCode.RATIO_NONPOS, r.errorCode)
    }

    @Test
    fun `干豆重为负判非法`() {
        val r = host.resolve(-3.0, 2.0, 0.5)
        assertFalse(r.isValid)
        assertEquals(TofublockCode.DRY_NEG, r.errorCode)
    }

    @Test
    fun `干豆重为NaN判非法`() {
        val r = host.resolve(Double.NaN, 2.0, 0.5)
        assertFalse(r.isValid)
        assertEquals(TofublockCode.DRY_NAN, r.errorCode)
    }

    @Test
    fun `浸泡倍数为NaN判非法`() {
        val r = host.resolve(5.0, Double.NaN, 0.5)
        assertFalse(r.isValid)
        assertEquals(TofublockCode.RATIO_NONPOS, r.errorCode)
    }

    @Test
    fun `含水率为负判越界`() {
        val r = host.resolve(5.0, 2.0, -0.1)
        assertFalse(r.isValid)
        assertEquals(TofublockCode.MOISTURE_RANGE, r.errorCode)
    }

    @Test
    fun `含水率高于一判越界`() {
        val r = host.resolve(5.0, 2.0, 1.2)
        assertFalse(r.isValid)
        assertEquals(TofublockCode.MOISTURE_RANGE, r.errorCode)
    }

    @Test
    fun `含水率为NaN判非法`() {
        val r = host.resolve(5.0, 2.0, Double.NaN)
        assertFalse(r.isValid)
        assertEquals(TofublockCode.MOISTURE_NAN, r.errorCode)
    }

    @Test
    fun `含水率边界零归属合法`() {
        val r = host.resolve(5.0, 2.0, 0.0)
        assertTrue(r.isValid)
    }

    @Test
    fun `含水率边界一归属合法`() {
        val r = host.resolve(5.0, 2.0, 1.0)
        assertTrue(r.isValid)
    }

    @Test
    fun `复核与首算结果一致幂等`() {
        val input = TofublockInput(8.0, 2.4, 0.6)
        val first = host.resolve(input)
        val second = host.recheck(input)
        assertEquals(first.wetBeanKg, second.wetBeanKg, 1e-9)
        assertEquals(first.soyMilkKg, second.soyMilkKg, 1e-9)
        assertEquals(first.errorCode, second.errorCode)
    }

    @Test
    fun `空批统计不算全可用`() {
        assertFalse(stats.allValid(emptyList()))
    }

    @Test
    fun `干净批次全可用为真`() {
        val list = listOf(host.resolve(6.0, 2.0, 0.5), host.resolve(4.0, 2.5, 0.55))
        assertTrue(stats.allValid(list))
    }

    @Test
    fun `错误码分组计数正确`() {
        val list = listOf(
            host.resolve(6.0, 2.0, 0.5),
            host.resolve(-1.0, 2.0, 0.5),
            host.resolve(4.0, 0.0, 0.5),
        )
        val group = stats.groupByCode(list)
        assertEquals(1, group[TofublockCode.OK])
        assertEquals(1, group[TofublockCode.DRY_NEG])
        assertEquals(1, group[TofublockCode.RATIO_NONPOS])
    }

    @Test
    fun `极大干豆重按比例推算不溢出`() {
        val r = host.resolve(1_000_000.0, 2.0, 0.5)
        assertTrue(r.isValid)
        assertEquals(2_000_000.0, r.wetBeanKg, 1e-6)
    }

    @Test
    fun `预览湿豆遇NaN回退零`() {
        assertEquals(0.0, host.previewWet(Double.NaN, 2.0), 1e-9)
        assertEquals(0.0, host.previewWet(5.0, 0.0), 1e-9)
    }
}
