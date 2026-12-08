package io.legado.app.core.host.readingchartarium14

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * readingchartarium14 图册曲率翻转状态机纯 JVM 单测。
 *
 * 判据回源 W635 §C：sheets [0,40]；窗口保留最近 3 条样本，
 * 凑够 3 条时 d1 = 最新-次新、d2 = 次新-最旧，符号相反且都非 0 记一次翻转；
 * scoreMilli = min(10000, flipCount * 2500)。
 * 断言按字段全等比对，改坏即红。
 */
class SheetCurvatureHostTest {

    // 空态：lastValue 0、flip 0、flipCount 0、scoreMilli 0，事件总数 0。
    @Test
    fun `sc14 empty state zero and keys`() {
        val host = SheetCurvatureHost()
        assertEquals(0, host.snapshot()["lastValue"])
        assertEquals(0, host.snapshot()["flip"])
        assertEquals(0, host.snapshot()["flipCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 快照键序：lastValue、flip、flipCount、scoreMilli。
    @Test
    fun `sc14 snapshot key order`() {
        val host = SheetCurvatureHost()
        assertEquals(
            listOf("lastValue", "flip", "flipCount", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 首条样本：窗口不足 3 条，不产生翻转。
    @Test
    fun `sc14 first sample no flip`() {
        val host = SheetCurvatureHost()
        host.dispatch(SheetCurvatureEvent.Fit(6))
        assertEquals(6, host.snapshot()["lastValue"])
        assertEquals(0, host.snapshot()["flip"])
        assertEquals(0, host.snapshot()["flipCount"])
    }

    // 第二条样本：窗口仍不足 3 条，不产生翻转。
    @Test
    fun `sc14 second sample no flip`() {
        val host = SheetCurvatureHost()
        host.dispatch(SheetCurvatureEvent.Fit(6))
        host.dispatch(SheetCurvatureEvent.Fit(12))
        assertEquals(0, host.snapshot()["flip"])
        assertEquals(0, host.snapshot()["flipCount"])
    }

    // 第三条单调上升：d1、d2 同为正号，不翻转。
    @Test
    fun `sc14 third monotonic rise no flip`() {
        val host = SheetCurvatureHost()
        host.dispatch(SheetCurvatureEvent.Fit(6))
        host.dispatch(SheetCurvatureEvent.Fit(12))
        host.dispatch(SheetCurvatureEvent.Fit(18))
        assertEquals(0, host.snapshot()["flip"])
        assertEquals(0, host.snapshot()["flipCount"])
    }

    // 权威基准 [6,12,18,24,21,15]：逐条命中 (flip, flipCount)。
    @Test
    fun `sc14 baseline sequence step by step`() {
        val host = SheetCurvatureHost()
        val sequence = listOf(6, 12, 18, 24, 21, 15)
        val expected = listOf(
            0 to 0,
            0 to 0,
            0 to 0,
            0 to 0,
            1 to 1,
            0 to 1,
        )
        sequence.forEachIndexed { index, value ->
            host.dispatch(SheetCurvatureEvent.Fit(value))
            assertEquals(expected[index].first, host.snapshot()["flip"])
            assertEquals(expected[index].second, host.snapshot()["flipCount"])
        }
    }

    // 谷底：先降后升 [30,10,25]，d1=15、d2=-20 符号相反，翻转一次。
    @Test
    fun `sc14 valley down then up flips once`() {
        val host = SheetCurvatureHost()
        host.dispatch(SheetCurvatureEvent.Fit(30))
        host.dispatch(SheetCurvatureEvent.Fit(10))
        host.dispatch(SheetCurvatureEvent.Fit(25))
        assertEquals(1, host.snapshot()["flip"])
        assertEquals(1, host.snapshot()["flipCount"])
    }

    // 第二次翻转：谷底再接峰谷 [30,10,25,18]，累计翻转 2 次。
    @Test
    fun `sc14 second reversal after peak valley`() {
        val host = SheetCurvatureHost()
        host.dispatch(SheetCurvatureEvent.Fit(30))
        host.dispatch(SheetCurvatureEvent.Fit(10))
        host.dispatch(SheetCurvatureEvent.Fit(25))
        host.dispatch(SheetCurvatureEvent.Fit(18))
        assertEquals(1, host.snapshot()["flip"])
        assertEquals(2, host.snapshot()["flipCount"])
    }

    // 翻转计数随多次折返累加：[30,10,25,18,35] 累计 3 次，scoreMilli 7500。
    @Test
    fun `sc14 flip count accumulates across reversals`() {
        val host = SheetCurvatureHost()
        host.dispatch(SheetCurvatureEvent.Fit(30))
        host.dispatch(SheetCurvatureEvent.Fit(10))
        host.dispatch(SheetCurvatureEvent.Fit(25))
        host.dispatch(SheetCurvatureEvent.Fit(18))
        host.dispatch(SheetCurvatureEvent.Fit(35))
        assertEquals(3, host.snapshot()["flipCount"])
        assertEquals(7500, host.snapshot()["scoreMilli"])
    }

    // 计分口径：一次翻转对应 2500 毫秒分。
    @Test
    fun `sc14 score milli equals count times 2500`() {
        val host = SheetCurvatureHost()
        host.dispatch(SheetCurvatureEvent.Fit(30))
        host.dispatch(SheetCurvatureEvent.Fit(10))
        host.dispatch(SheetCurvatureEvent.Fit(25))
        assertEquals(2500, host.snapshot()["scoreMilli"])
    }

    // 计分截断：五次翻转仍按上限 10000 出分。
    @Test
    fun `sc14 score milli capped at ten thousand`() {
        val host = SheetCurvatureHost()
        host.dispatch(SheetCurvatureEvent.Fit(30))
        host.dispatch(SheetCurvatureEvent.Fit(10))
        host.dispatch(SheetCurvatureEvent.Fit(25))
        host.dispatch(SheetCurvatureEvent.Fit(18))
        host.dispatch(SheetCurvatureEvent.Fit(35))
        host.dispatch(SheetCurvatureEvent.Fit(12))
        host.dispatch(SheetCurvatureEvent.Fit(30))
        assertEquals(5, host.snapshot()["flipCount"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 平顶序列：d1=0、d2=0，两侧都非 0 条件不满足，不翻转。
    @Test
    fun `sc14 constant sequence no flip`() {
        val host = SheetCurvatureHost()
        host.dispatch(SheetCurvatureEvent.Fit(20))
        host.dispatch(SheetCurvatureEvent.Fit(20))
        host.dispatch(SheetCurvatureEvent.Fit(20))
        assertEquals(0, host.snapshot()["flip"])
        assertEquals(0, host.snapshot()["flipCount"])
    }

    // Reset 复原：清窗口与翻转计数；后续上升三样本不继承旧窗口。
    @Test
    fun `sc14 reset clears window and count`() {
        val host = SheetCurvatureHost()
        host.dispatch(SheetCurvatureEvent.Fit(6))
        host.dispatch(SheetCurvatureEvent.Fit(12))
        host.dispatch(SheetCurvatureEvent.Fit(18))
        host.dispatch(SheetCurvatureEvent.Fit(24))
        host.dispatch(SheetCurvatureEvent.Fit(21))
        host.dispatch(SheetCurvatureEvent.Reset)
        assertEquals(SheetCurvatureModel(0, 0, 0), host.state())
        assertEquals(0, host.snapshot()["flipCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        host.dispatch(SheetCurvatureEvent.Fit(5))
        host.dispatch(SheetCurvatureEvent.Fit(15))
        host.dispatch(SheetCurvatureEvent.Fit(25))
        assertEquals(0, host.snapshot()["flip"])
        assertEquals(0, host.snapshot()["flipCount"])
    }

    // 空态 Reset 算幂等：success 不加。
    @Test
    fun `sc14 reset on empty is idempotent`() {
        val host = SheetCurvatureHost()
        host.dispatch(SheetCurvatureEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 钳制上界：60 钳到 40，计 sheetsClampCount，入窗值为 40。
    @Test
    fun `sc14 clamp upper bound counts and clamps value`() {
        val host = SheetCurvatureHost()
        host.dispatch(SheetCurvatureEvent.Fit(60))
        assertEquals(40, host.state().sheets)
        assertEquals(40, host.snapshot()["lastValue"])
        assertEquals(1, host.statsSnapshot()["sheetsClampCount"])
    }

    // 钳制下界：-7 钳到 0，计 sheetsClampCount，入窗值为 0。
    @Test
    fun `sc14 clamp lower bound counts and clamps value`() {
        val host = SheetCurvatureHost()
        host.dispatch(SheetCurvatureEvent.Fit(-7))
        assertEquals(0, host.state().sheets)
        assertEquals(0, host.snapshot()["lastValue"])
        assertEquals(1, host.statsSnapshot()["sheetsClampCount"])
    }

    // 钳后值入窗：60→40、40、0，窗口 [40,40,0]，d2=0 不翻转。
    @Test
    fun `sc14 clamped value enters window`() {
        val host = SheetCurvatureHost()
        host.dispatch(SheetCurvatureEvent.Fit(60))
        host.dispatch(SheetCurvatureEvent.Fit(40))
        host.dispatch(SheetCurvatureEvent.Fit(0))
        assertEquals(0, host.snapshot()["lastValue"])
        assertEquals(0, host.snapshot()["flip"])
        assertEquals(0, host.snapshot()["flipCount"])
        assertEquals(1, host.statsSnapshot()["sheetsClampCount"])
    }

    // 不变式：eventTotal == successCount + idempotentCount。
    @Test
    fun `sc14 invariant event total equals breakdown`() {
        val host = SheetCurvatureHost()
        host.dispatch(SheetCurvatureEvent.Fit(6))
        host.dispatch(SheetCurvatureEvent.Fit(6))
        host.dispatch(SheetCurvatureEvent.Fit(-1))
        host.dispatch(SheetCurvatureEvent.Fit(24))
        host.dispatch(SheetCurvatureEvent.Fit(21))
        val stats = host.statsSnapshot()
        assertEquals(
            stats["eventTotal"],
            stats["successCount"]!! + stats["idempotentCount"]!!,
        )
        assertEquals(1, host.statsSnapshot()["sheetsClampCount"])
    }
}
