package io.legado.app.core.host.oilpressform

import io.legado.app.core.host.oilpressform.FormError.LengthInvalid
import io.legado.app.core.host.oilpressform.FormError.LayerInvalid
import io.legado.app.core.host.oilpressform.FormError.WedgeInvalid
import io.legado.app.core.host.oilpressform.FormError.WidthInvalid
import io.legado.app.core.host.oilpressform.FormSpec.Companion.BASE_OIL_CONTENT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 榨具形制宿主测试：覆盖正常推算、边界值、非法入参、幂等与空态。
 * 口径：只断言可观测的状态字段，不依赖内部计数；时间戳统一取 1000L。
 */
class OilpressformHostTest {

    private val host = OilpressformHost()
    private val nowMs = 1000L

    @Test
    fun `正常入参返回合法状态`() {
        val state = host.submit(300.0, 200.0, 40.0, 80.0, nowMs)
        assertTrue(state.valid)
        assertNull(state.error)
    }

    @Test
    fun `单次压榨料坯质量为正`() {
        val state = host.submit(300.0, 200.0, 40.0, 80.0, nowMs)
        assertTrue(state.batchKg > 0.0)
    }

    @Test
    fun `压强估算为正且有限`() {
        val state = host.submit(300.0, 200.0, 40.0, 80.0, nowMs)
        assertTrue(state.pressureKpa > 0.0)
        assertFalse(state.pressureKpa.isInfinite())
    }

    @Test
    fun `出油率落在零到基准含油率之间`() {
        val state = host.submit(300.0, 200.0, 40.0, 80.0, nowMs)
        assertTrue(state.yieldRate >= 0.0)
        assertTrue(state.yieldRate <= BASE_OIL_CONTENT)
    }

    @Test
    fun `长度为负返回长度错误码`() {
        val state = host.submit(-10.0, 200.0, 40.0, 80.0, nowMs)
        assertFalse(state.valid)
        assertEquals(LengthInvalid, state.error)
    }

    @Test
    fun `长度超上限返回长度错误码`() {
        val state = host.submit(5000.0, 200.0, 40.0, 80.0, nowMs)
        assertFalse(state.valid)
        assertEquals(LengthInvalid, state.error)
    }

    @Test
    fun `宽度为零返回宽度错误码`() {
        val state = host.submit(300.0, 0.0, 40.0, 80.0, nowMs)
        assertFalse(state.valid)
        assertEquals(WidthInvalid, state.error)
    }

    @Test
    fun `楔厚为零返回楔厚错误码且不抛除零`() {
        val state = host.submit(300.0, 200.0, 0.0, 80.0, nowMs)
        assertFalse(state.valid)
        assertEquals(WedgeInvalid, state.error)
        assertEquals(0.0, state.pressureKpa, 0.0)
    }

    @Test
    fun `料层厚为负返回料层错误码`() {
        val state = host.submit(300.0, 200.0, 40.0, -5.0, nowMs)
        assertFalse(state.valid)
        assertEquals(LayerInvalid, state.error)
    }

    @Test
    fun `料层厚为零返回料层错误码`() {
        val state = host.submit(300.0, 200.0, 40.0, 0.0, nowMs)
        assertFalse(state.valid)
        assertEquals(LayerInvalid, state.error)
    }

    @Test
    fun `全部参数为 NaN 返回错误码不抛异常`() {
        val state = host.submit(Double.NaN, Double.NaN, Double.NaN, Double.NaN, nowMs)
        assertFalse(state.valid)
        assertNotNull(state.error)
    }

    @Test
    fun `极巨参数被区间拦截`() {
        val state = host.submit(1.0e9, 1.0e9, 1.0e9, 1.0e9, nowMs)
        assertFalse(state.valid)
        assertEquals(LengthInvalid, state.error)
    }

    @Test
    fun `极微宽度低于下限返回宽度错误码`() {
        val state = host.submit(300.0, 0.001, 40.0, 80.0, nowMs)
        assertFalse(state.valid)
        assertEquals(WidthInvalid, state.error)
    }

    @Test
    fun `边界下限长度判定合法`() {
        val state = host.submit(10.0, 10.0, 1.0, 1.0, nowMs)
        assertTrue(state.valid)
    }

    @Test
    fun `边界上限长度判定合法`() {
        val state = host.submit(2000.0, 2000.0, 120.0, 300.0, nowMs)
        assertTrue(state.valid)
    }

    // 楔厚恰好等于下限 1.0：inRange 为 `>= minWedgeMm`，等于下限合法；
    // 其余取中段 300/200/80，手算落入合法状态。
    @Test
    fun `楔厚恰好等于下限仍合法`() {
        val state = host.submit(300.0, 200.0, 1.0, 80.0, nowMs)
        assertTrue(state.valid)
    }

    // 楔厚恰好等于上限 120.0：inRange 为 `<= maxWedgeMm`，等于上限合法；
    // 其余取中段 300/200/80，手算落入合法状态。
    @Test
    fun `楔厚恰好等于上限仍合法`() {
        val state = host.submit(300.0, 200.0, 120.0, 80.0, nowMs)
        assertTrue(state.valid)
    }

    // 手算：inRange 为闭区间 `>= lo && <= hi`，紧邻下限外第一值即落对应错误码：
    // 长 9.999<10.0、宽 9.999<10.0、楔 0.999<1.0、层 0.999<1.0。
    @Test
    fun `紧邻各下限外第一值返回对应错误码`() {
        assertEquals(LengthInvalid, host.submit(9.999, 200.0, 40.0, 80.0, nowMs).error)
        assertEquals(WidthInvalid, host.submit(300.0, 9.999, 40.0, 80.0, nowMs).error)
        assertEquals(WedgeInvalid, host.submit(300.0, 200.0, 0.999, 80.0, nowMs).error)
        assertEquals(LayerInvalid, host.submit(300.0, 200.0, 40.0, 0.999, nowMs).error)
    }

    // 紧邻上限外第一值：长 2000.001>2000.0、宽 2000.001>2000.0、
    // 楔 120.001>120.0、层 300.001>300.0，各落对应错误码。
    @Test
    fun `紧邻各上限外第一值返回对应错误码`() {
        assertEquals(LengthInvalid, host.submit(2000.001, 2000.0, 120.0, 300.0, nowMs).error)
        assertEquals(WidthInvalid, host.submit(300.0, 2000.001, 40.0, 80.0, nowMs).error)
        assertEquals(WedgeInvalid, host.submit(300.0, 200.0, 120.001, 80.0, nowMs).error)
        assertEquals(LayerInvalid, host.submit(300.0, 200.0, 40.0, 300.001, nowMs).error)
    }

    @Test
    fun `相同入参两次推算结果等值幂等`() {
        val first = host.submit(300.0, 200.0, 40.0, 80.0, nowMs)
        val second = host.submit(300.0, 200.0, 40.0, 80.0, nowMs)
        assertEquals(first.batchKg, second.batchKg, 1.0e-9)
        assertEquals(first.pressureKpa, second.pressureKpa, 1.0e-9)
        assertEquals(first.yieldRate, second.yieldRate, 1.0e-9)
    }

    @Test
    fun `复位后回到空态`() {
        host.submit(300.0, 200.0, 40.0, 80.0, nowMs)
        val empty = host.reset(nowMs)
        assertFalse(empty.valid)
        assertNull(empty.error)
        assertEquals(0.0, empty.batchKg, 0.0)
    }

    @Test
    fun `统计件记录合法与拒绝计数`() {
        host.submit(300.0, 200.0, 40.0, 80.0, nowMs)
        host.submit(-1.0, 200.0, 40.0, 80.0, nowMs)
        val stats = host.stats()
        assertEquals(2, stats.submissions)
        assertEquals(1, stats.validCount)
        assertEquals(1, stats.rejectedCount)
    }

    @Test
    fun `槽底面积为正有限`() {
        val state = host.submit(300.0, 200.0, 40.0, 80.0, nowMs)
        assertTrue(state.areaCm2 > 0.0)
        assertFalse(state.areaCm2.isInfinite())
    }

    @Test
    fun `压紧效率落在零到一之间`() {
        val state = host.submit(300.0, 200.0, 40.0, 80.0, nowMs)
        assertTrue(state.efficiency >= 0.0)
        assertTrue(state.efficiency <= 1.0)
    }

    @Test
    fun `估算出油质量不超过料坯质量`() {
        val state = host.submit(300.0, 200.0, 40.0, 80.0, nowMs)
        assertTrue(state.oilMassKg >= 0.0)
        assertTrue(state.oilMassKg <= state.batchKg)
    }

    @Test
    fun `合法推算带压强量级标签`() {
        val state = host.submit(300.0, 200.0, 40.0, 80.0, nowMs)
        assertNotNull(state.band)
    }

    @Test
    fun `统计空态计数全零`() {
        val stats = OilpressformStats.Empty
        assertEquals(0, stats.submissions)
        assertEquals(0, stats.validCount)
        assertEquals(0.0, stats.validRatio(), 0.0)
    }
}
