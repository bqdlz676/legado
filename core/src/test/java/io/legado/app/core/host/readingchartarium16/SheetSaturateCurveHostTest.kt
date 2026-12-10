package io.legado.app.core.host.readingchartarium16

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * readingchartarium16 阅览图卷饱和曲线状态机纯 JVM 单测。
 *
 * 判据回源 W639 §C：sheets [0, 40]、ref = 25；
 * scoreMilli = round(10000.0 * v / (v + ref))，v 为钳后整数值，half-up 取整；
 * v = ref 正好 5000，v = 0 得 0，满量程仍小于 10000。
 * 断言按字段全等比对，改坏即红。
 */
class SheetSaturateCurveHostTest {

    // 空态：字段 0、scoreMilli 0、pushCount 0、clampCount 0。
    @Test
    fun `rc16 empty state value zero score zero counts zero`() {
        val host = SheetSaturateCurveHost()
        assertEquals(0, host.state().sheets)
        assertEquals(0, host.snapshot()["value"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["pushCount"])
        assertEquals(0, host.snapshot()["clampCount"])
    }

    // 空态快照键序：value、scoreMilli、pushCount、clampCount。
    @Test
    fun `rc16 snapshot keys order`() {
        val host = SheetSaturateCurveHost()
        assertEquals(
            listOf("value", "scoreMilli", "pushCount", "clampCount"),
            host.snapshot().keys.toList(),
        )
    }

    // v = 0 得 0：Push(0) 接受，pushCount +1，无钳制。
    @Test
    fun `rc16 push zero yields score zero`() {
        val host = SheetSaturateCurveHost()
        host.dispatch(SheetSaturateCurveEvent.Push(0))
        assertEquals(0, host.state().sheets)
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(1, host.snapshot()["pushCount"])
        assertEquals(0, host.snapshot()["clampCount"])
    }

    // v = ref 正好 5000：Push(25)。
    @Test
    fun `rc16 push ref yields five thousand`() {
        val host = SheetSaturateCurveHost()
        host.dispatch(SheetSaturateCurveEvent.Push(25))
        assertEquals(25, host.state().sheets)
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 基准序列首项：10 → 2857。
    @Test
    fun `rc16 baseline ten yields two thousand eight hundred fifty seven`() {
        val host = SheetSaturateCurveHost()
        host.dispatch(SheetSaturateCurveEvent.Push(10))
        assertEquals(10, host.state().sheets)
        assertEquals(2857, host.snapshot()["scoreMilli"])
    }

    // 基准序列第三项：40 → 6154（满量程饱和高位）。
    @Test
    fun `rc16 baseline forty yields six thousand one hundred fifty four`() {
        val host = SheetSaturateCurveHost()
        host.dispatch(SheetSaturateCurveEvent.Push(40))
        assertEquals(40, host.state().sheets)
        assertEquals(6154, host.snapshot()["scoreMilli"])
    }

    // 基准序列第四项：0 → 0。
    @Test
    fun `rc16 baseline zero yields zero`() {
        val host = SheetSaturateCurveHost()
        host.dispatch(SheetSaturateCurveEvent.Push(0))
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 基准序列末项：5 → 1667。
    @Test
    fun `rc16 baseline five yields one thousand six hundred sixty seven`() {
        val host = SheetSaturateCurveHost()
        host.dispatch(SheetSaturateCurveEvent.Push(5))
        assertEquals(5, host.state().sheets)
        assertEquals(1667, host.snapshot()["scoreMilli"])
    }

    // 满量程仍小于 10000：饱和曲线有上界，永远达不到 10000。
    @Test
    fun `rc16 full range score below ten thousand`() {
        val host = SheetSaturateCurveHost()
        host.dispatch(SheetSaturateCurveEvent.Push(40))
        assertEquals(6154, host.snapshot()["scoreMilli"])
        assertTrue(host.snapshot()["scoreMilli"]!! < 10000)
    }

    // 钳制上界：50 钳到 40，clampCount +1，得分用钳后值 40 计算。
    @Test
    fun `rc16 clamp upper bound uses clamped value`() {
        val host = SheetSaturateCurveHost()
        host.dispatch(SheetSaturateCurveEvent.Push(50))
        assertEquals(40, host.state().sheets)
        assertEquals(6154, host.snapshot()["scoreMilli"])
        assertEquals(1, host.snapshot()["clampCount"])
    }

    // 钳制下界：-3 钳到 0，clampCount +1，得分 0。
    @Test
    fun `rc16 clamp lower bound negative to zero`() {
        val host = SheetSaturateCurveHost()
        host.dispatch(SheetSaturateCurveEvent.Push(-3))
        assertEquals(0, host.state().sheets)
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(1, host.snapshot()["clampCount"])
    }

    // pushCount 累加：三次推送一律 +1。
    @Test
    fun `rc16 push count accumulates across pushes`() {
        val host = SheetSaturateCurveHost()
        host.dispatch(SheetSaturateCurveEvent.Push(10))
        host.dispatch(SheetSaturateCurveEvent.Push(25))
        host.dispatch(SheetSaturateCurveEvent.Push(40))
        assertEquals(3, host.snapshot()["pushCount"])
    }

    // clampCount 只在被钳时累加：正常推送后再越界一次，计数为 1。
    @Test
    fun `rc16 clamp count only increments when clamped`() {
        val host = SheetSaturateCurveHost()
        host.dispatch(SheetSaturateCurveEvent.Push(10))
        host.dispatch(SheetSaturateCurveEvent.Push(50))
        assertEquals(1, host.snapshot()["clampCount"])
    }

    // state() 返回当前不可变 Model，字段与快照一致。
    @Test
    fun `rc16 state returns current model`() {
        val host = SheetSaturateCurveHost()
        host.dispatch(SheetSaturateCurveEvent.Push(40))
        assertEquals(40, host.state().sheets)
        assertEquals(host.state().sheets, host.snapshot()["value"])
    }

    // reset() 归零：置高后复位，字段、pushCount、clampCount、得分全部清零。
    @Test
    fun `rc16 reset restores empty and clears counts`() {
        val host = SheetSaturateCurveHost()
        host.dispatch(SheetSaturateCurveEvent.Push(40))
        host.dispatch(SheetSaturateCurveEvent.Reset)
        assertEquals(0, host.state().sheets)
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["pushCount"])
        assertEquals(0, host.snapshot()["clampCount"])
    }

    // 空态 Reset 仍是全零。
    @Test
    fun `rc16 reset on empty stays zero`() {
        val host = SheetSaturateCurveHost()
        host.dispatch(SheetSaturateCurveEvent.Reset)
        assertEquals(0, host.state().sheets)
        assertEquals(0, host.snapshot()["pushCount"])
        assertEquals(0, host.snapshot()["clampCount"])
    }

    // 连续多推送终态：10 → 40，终值 40、得分 6154、pushCount 2。
    @Test
    fun `rc16 multi push final state and score`() {
        val host = SheetSaturateCurveHost()
        host.dispatch(SheetSaturateCurveEvent.Push(10))
        host.dispatch(SheetSaturateCurveEvent.Push(40))
        assertEquals(40, host.state().sheets)
        assertEquals(6154, host.snapshot()["scoreMilli"])
        assertEquals(2, host.snapshot()["pushCount"])
    }

    // half-up 取整：400000/65 = 6153.846，四舍五入为 6154。
    @Test
    fun `rc16 half up rounding surplus fraction up`() {
        val host = SheetSaturateCurveHost()
        host.dispatch(SheetSaturateCurveEvent.Push(40))
        assertEquals(6154, host.snapshot()["scoreMilli"])
    }
}
