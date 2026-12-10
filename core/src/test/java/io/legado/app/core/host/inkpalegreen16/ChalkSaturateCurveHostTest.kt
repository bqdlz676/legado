package io.legado.app.core.host.inkpalegreen16

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * inkpalegreen16 淡青粉笔饱和曲线状态机纯 JVM 单测。
 *
 * 判据回源 W639 §B：chalk [0, 9]、ref = 5；
 * scoreMilli = round(10000.0 * v / (v + ref))，v 为钳后整数值，half-up 取整；
 * v = ref 正好 5000，v = 0 得 0，满量程仍小于 10000。
 * 断言按字段全等比对，改坏即红。
 */
class ChalkSaturateCurveHostTest {

    // 空态：字段 0、scoreMilli 0、pushCount 0、clampCount 0。
    @Test
    fun `ip16 empty state value zero score zero counts zero`() {
        val host = ChalkSaturateCurveHost()
        assertEquals(0, host.state().chalk)
        assertEquals(0, host.snapshot()["value"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["pushCount"])
        assertEquals(0, host.snapshot()["clampCount"])
    }

    // 空态快照键序：value、scoreMilli、pushCount、clampCount。
    @Test
    fun `ip16 snapshot keys order`() {
        val host = ChalkSaturateCurveHost()
        assertEquals(
            listOf("value", "scoreMilli", "pushCount", "clampCount"),
            host.snapshot().keys.toList(),
        )
    }

    // v = 0 得 0：Push(0) 接受，pushCount +1，无钳制。
    @Test
    fun `ip16 push zero yields score zero`() {
        val host = ChalkSaturateCurveHost()
        host.dispatch(ChalkSaturateCurveEvent.Push(0))
        assertEquals(0, host.state().chalk)
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(1, host.snapshot()["pushCount"])
        assertEquals(0, host.snapshot()["clampCount"])
    }

    // v = ref 正好 5000：Push(5)。
    @Test
    fun `ip16 push ref yields five thousand`() {
        val host = ChalkSaturateCurveHost()
        host.dispatch(ChalkSaturateCurveEvent.Push(5))
        assertEquals(5, host.state().chalk)
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 基准序列首项：3 → 3750。
    @Test
    fun `ip16 baseline three yields three thousand seven hundred fifty`() {
        val host = ChalkSaturateCurveHost()
        host.dispatch(ChalkSaturateCurveEvent.Push(3))
        assertEquals(3, host.state().chalk)
        assertEquals(3750, host.snapshot()["scoreMilli"])
    }

    // 基准序列第三项：9 → 6429（满量程饱和高位）。
    @Test
    fun `ip16 baseline nine yields six thousand four hundred twenty nine`() {
        val host = ChalkSaturateCurveHost()
        host.dispatch(ChalkSaturateCurveEvent.Push(9))
        assertEquals(9, host.state().chalk)
        assertEquals(6429, host.snapshot()["scoreMilli"])
    }

    // 基准序列第四项：0 → 0。
    @Test
    fun `ip16 baseline zero yields zero`() {
        val host = ChalkSaturateCurveHost()
        host.dispatch(ChalkSaturateCurveEvent.Push(0))
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 基准序列末项：1 → 1667。
    @Test
    fun `ip16 baseline one yields one thousand six hundred sixty seven`() {
        val host = ChalkSaturateCurveHost()
        host.dispatch(ChalkSaturateCurveEvent.Push(1))
        assertEquals(1, host.state().chalk)
        assertEquals(1667, host.snapshot()["scoreMilli"])
    }

    // 满量程仍小于 10000：饱和曲线有上界，永远达不到 10000。
    @Test
    fun `ip16 full range score below ten thousand`() {
        val host = ChalkSaturateCurveHost()
        host.dispatch(ChalkSaturateCurveEvent.Push(9))
        assertEquals(6429, host.snapshot()["scoreMilli"])
        assertTrue(host.snapshot()["scoreMilli"]!! < 10000)
    }

    // 钳制上界：19 钳到 9，clampCount +1，得分用钳后值 9 计算。
    @Test
    fun `ip16 clamp upper bound uses clamped value`() {
        val host = ChalkSaturateCurveHost()
        host.dispatch(ChalkSaturateCurveEvent.Push(19))
        assertEquals(9, host.state().chalk)
        assertEquals(6429, host.snapshot()["scoreMilli"])
        assertEquals(1, host.snapshot()["clampCount"])
    }

    // 钳制下界：-3 钳到 0，clampCount +1，得分 0。
    @Test
    fun `ip16 clamp lower bound negative to zero`() {
        val host = ChalkSaturateCurveHost()
        host.dispatch(ChalkSaturateCurveEvent.Push(-3))
        assertEquals(0, host.state().chalk)
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(1, host.snapshot()["clampCount"])
    }

    // pushCount 累加：三次推送一律 +1。
    @Test
    fun `ip16 push count accumulates across pushes`() {
        val host = ChalkSaturateCurveHost()
        host.dispatch(ChalkSaturateCurveEvent.Push(3))
        host.dispatch(ChalkSaturateCurveEvent.Push(5))
        host.dispatch(ChalkSaturateCurveEvent.Push(9))
        assertEquals(3, host.snapshot()["pushCount"])
    }

    // clampCount 只在被钳时累加：正常推送后再越界一次，计数为 1。
    @Test
    fun `ip16 clamp count only increments when clamped`() {
        val host = ChalkSaturateCurveHost()
        host.dispatch(ChalkSaturateCurveEvent.Push(3))
        host.dispatch(ChalkSaturateCurveEvent.Push(19))
        assertEquals(1, host.snapshot()["clampCount"])
    }

    // state() 返回当前不可变 Model，字段与快照一致。
    @Test
    fun `ip16 state returns current model`() {
        val host = ChalkSaturateCurveHost()
        host.dispatch(ChalkSaturateCurveEvent.Push(9))
        assertEquals(9, host.state().chalk)
        assertEquals(host.state().chalk, host.snapshot()["value"])
    }

    // reset() 归零：置高后复位，字段、pushCount、clampCount、得分全部清零。
    @Test
    fun `ip16 reset restores empty and clears counts`() {
        val host = ChalkSaturateCurveHost()
        host.dispatch(ChalkSaturateCurveEvent.Push(9))
        host.dispatch(ChalkSaturateCurveEvent.Reset)
        assertEquals(0, host.state().chalk)
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["pushCount"])
        assertEquals(0, host.snapshot()["clampCount"])
    }

    // 空态 Reset 仍是全零。
    @Test
    fun `ip16 reset on empty stays zero`() {
        val host = ChalkSaturateCurveHost()
        host.dispatch(ChalkSaturateCurveEvent.Reset)
        assertEquals(0, host.state().chalk)
        assertEquals(0, host.snapshot()["pushCount"])
        assertEquals(0, host.snapshot()["clampCount"])
    }

    // 连续多推送终态：3 → 9，终值 9、得分 6429、pushCount 2。
    @Test
    fun `ip16 multi push final state and score`() {
        val host = ChalkSaturateCurveHost()
        host.dispatch(ChalkSaturateCurveEvent.Push(3))
        host.dispatch(ChalkSaturateCurveEvent.Push(9))
        assertEquals(9, host.state().chalk)
        assertEquals(6429, host.snapshot()["scoreMilli"])
        assertEquals(2, host.snapshot()["pushCount"])
    }

    // half-up 取整：90000/14 = 6428.571，四舍五入为 6429。
    @Test
    fun `ip16 half up rounding surplus fraction up`() {
        val host = ChalkSaturateCurveHost()
        host.dispatch(ChalkSaturateCurveEvent.Push(9))
        assertEquals(6429, host.snapshot()["scoreMilli"])
    }
}
