package io.legado.app.core.host.shelfmeniscus16

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shelfmeniscus16 液面跨距饱和曲线状态机纯 JVM 单测。
 *
 * 判据回源 W639 §A：span [0, 20]、ref = 12；
 * scoreMilli = round(10000.0 * v / (v + ref))，v 为钳后整数值，half-up 取整；
 * v = ref 正好 5000，v = 0 得 0，满量程仍小于 10000。
 * 断言按字段全等比对，改坏即红。
 */
class SpanSaturateCurveHostTest {

    // 空态：字段 0、scoreMilli 0、pushCount 0、clampCount 0。
    @Test
    fun `sm16 empty state value zero score zero counts zero`() {
        val host = SpanSaturateCurveHost()
        assertEquals(0, host.state().span)
        assertEquals(0, host.snapshot()["value"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["pushCount"])
        assertEquals(0, host.snapshot()["clampCount"])
    }

    // 空态快照键序：value、scoreMilli、pushCount、clampCount。
    @Test
    fun `sm16 snapshot keys order`() {
        val host = SpanSaturateCurveHost()
        assertEquals(
            listOf("value", "scoreMilli", "pushCount", "clampCount"),
            host.snapshot().keys.toList(),
        )
    }

    // v = 0 得 0：Push(0) 接受，pushCount +1，无钳制。
    @Test
    fun `sm16 push zero yields score zero`() {
        val host = SpanSaturateCurveHost()
        host.dispatch(SpanSaturateCurveEvent.Push(0))
        assertEquals(0, host.state().span)
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(1, host.snapshot()["pushCount"])
        assertEquals(0, host.snapshot()["clampCount"])
    }

    // v = ref 正好 5000：Push(12)。
    @Test
    fun `sm16 push ref yields five thousand`() {
        val host = SpanSaturateCurveHost()
        host.dispatch(SpanSaturateCurveEvent.Push(12))
        assertEquals(12, host.state().span)
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 基准序列首项：6 → 3333。
    @Test
    fun `sm16 baseline six yields three thousand three hundred thirty three`() {
        val host = SpanSaturateCurveHost()
        host.dispatch(SpanSaturateCurveEvent.Push(6))
        assertEquals(6, host.state().span)
        assertEquals(3333, host.snapshot()["scoreMilli"])
    }

    // 基准序列第三项：18 → 6000（2*ref 附近的饱和高位）。
    @Test
    fun `sm16 baseline eighteen yields six thousand`() {
        val host = SpanSaturateCurveHost()
        host.dispatch(SpanSaturateCurveEvent.Push(18))
        assertEquals(18, host.state().span)
        assertEquals(6000, host.snapshot()["scoreMilli"])
    }

    // 基准序列第四项：0 → 0。
    @Test
    fun `sm16 baseline zero yields zero`() {
        val host = SpanSaturateCurveHost()
        host.dispatch(SpanSaturateCurveEvent.Push(0))
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 基准序列末项：20 → 6250。
    @Test
    fun `sm16 baseline twenty yields six thousand two hundred fifty`() {
        val host = SpanSaturateCurveHost()
        host.dispatch(SpanSaturateCurveEvent.Push(20))
        assertEquals(20, host.state().span)
        assertEquals(6250, host.snapshot()["scoreMilli"])
    }

    // 满量程仍小于 10000：饱和曲线有上界，永远达不到 10000。
    @Test
    fun `sm16 full range score below ten thousand`() {
        val host = SpanSaturateCurveHost()
        host.dispatch(SpanSaturateCurveEvent.Push(20))
        assertEquals(6250, host.snapshot()["scoreMilli"])
        assertTrue(host.snapshot()["scoreMilli"]!! < 10000)
    }

    // 钳制上界：30 钳到 20，clampCount +1，得分用钳后值 20 计算。
    @Test
    fun `sm16 clamp upper bound uses clamped value`() {
        val host = SpanSaturateCurveHost()
        host.dispatch(SpanSaturateCurveEvent.Push(30))
        assertEquals(20, host.state().span)
        assertEquals(6250, host.snapshot()["scoreMilli"])
        assertEquals(1, host.snapshot()["clampCount"])
    }

    // 钳制下界：-3 钳到 0，clampCount +1，得分 0。
    @Test
    fun `sm16 clamp lower bound negative to zero`() {
        val host = SpanSaturateCurveHost()
        host.dispatch(SpanSaturateCurveEvent.Push(-3))
        assertEquals(0, host.state().span)
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(1, host.snapshot()["clampCount"])
    }

    // pushCount 累加：三次推送一律 +1。
    @Test
    fun `sm16 push count accumulates across pushes`() {
        val host = SpanSaturateCurveHost()
        host.dispatch(SpanSaturateCurveEvent.Push(6))
        host.dispatch(SpanSaturateCurveEvent.Push(12))
        host.dispatch(SpanSaturateCurveEvent.Push(18))
        assertEquals(3, host.snapshot()["pushCount"])
    }

    // clampCount 只在被钳时累加：正常推送后再越界一次，计数为 1。
    @Test
    fun `sm16 clamp count only increments when clamped`() {
        val host = SpanSaturateCurveHost()
        host.dispatch(SpanSaturateCurveEvent.Push(6))
        host.dispatch(SpanSaturateCurveEvent.Push(30))
        assertEquals(1, host.snapshot()["clampCount"])
    }

    // state() 返回当前不可变 Model，字段与快照一致。
    @Test
    fun `sm16 state returns current model`() {
        val host = SpanSaturateCurveHost()
        host.dispatch(SpanSaturateCurveEvent.Push(18))
        assertEquals(18, host.state().span)
        assertEquals(host.state().span, host.snapshot()["value"])
    }

    // reset() 归零：置高后复位，字段、pushCount、clampCount、得分全部清零。
    @Test
    fun `sm16 reset restores empty and clears counts`() {
        val host = SpanSaturateCurveHost()
        host.dispatch(SpanSaturateCurveEvent.Push(20))
        host.dispatch(SpanSaturateCurveEvent.Reset)
        assertEquals(0, host.state().span)
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["pushCount"])
        assertEquals(0, host.snapshot()["clampCount"])
    }

    // 空态 Reset 仍是全零。
    @Test
    fun `sm16 reset on empty stays zero`() {
        val host = SpanSaturateCurveHost()
        host.dispatch(SpanSaturateCurveEvent.Reset)
        assertEquals(0, host.state().span)
        assertEquals(0, host.snapshot()["pushCount"])
        assertEquals(0, host.snapshot()["clampCount"])
    }

    // 连续多推送终态：6 → 18，终值 18、得分 6000、pushCount 2。
    @Test
    fun `sm16 multi push final state and score`() {
        val host = SpanSaturateCurveHost()
        host.dispatch(SpanSaturateCurveEvent.Push(6))
        host.dispatch(SpanSaturateCurveEvent.Push(18))
        assertEquals(18, host.state().span)
        assertEquals(6000, host.snapshot()["scoreMilli"])
        assertEquals(2, host.snapshot()["pushCount"])
    }

    // half-up 取整：20000/14 = 1428.571，四舍五入为 1429。
    @Test
    fun `sm16 half up rounding surplus fraction up`() {
        val host = SpanSaturateCurveHost()
        host.dispatch(SpanSaturateCurveEvent.Push(2))
        assertEquals(1429, host.snapshot()["scoreMilli"])
    }
}
