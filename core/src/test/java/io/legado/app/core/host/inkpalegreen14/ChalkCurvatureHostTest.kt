package io.legado.app.core.host.inkpalegreen14

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * inkpalegreen14 粉笔曲率翻转状态机纯 JVM 单测。
 *
 * 判据回源 W635 §B：chalk [0,9]；窗口保留最近 3 条样本，
 * 凑够 3 条时 d1 = 最新-次新、d2 = 次新-最旧，符号相反且都非 0 记一次翻转；
 * scoreMilli = min(10000, flipCount * 2500)。
 * 断言按字段全等比对，改坏即红。
 */
class ChalkCurvatureHostTest {

    // 空态：lastValue 0、flip 0、flipCount 0、scoreMilli 0，事件总数 0。
    @Test
    fun `cc14 empty state zero and keys`() {
        val host = ChalkCurvatureHost()
        assertEquals(0, host.snapshot()["lastValue"])
        assertEquals(0, host.snapshot()["flip"])
        assertEquals(0, host.snapshot()["flipCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 快照键序：lastValue、flip、flipCount、scoreMilli。
    @Test
    fun `cc14 snapshot key order`() {
        val host = ChalkCurvatureHost()
        assertEquals(
            listOf("lastValue", "flip", "flipCount", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 首条样本：窗口不足 3 条，不产生翻转。
    @Test
    fun `cc14 first sample no flip`() {
        val host = ChalkCurvatureHost()
        host.dispatch(ChalkCurvatureEvent.Fit(2))
        assertEquals(2, host.snapshot()["lastValue"])
        assertEquals(0, host.snapshot()["flip"])
        assertEquals(0, host.snapshot()["flipCount"])
    }

    // 第二条样本：窗口仍不足 3 条，不产生翻转。
    @Test
    fun `cc14 second sample no flip`() {
        val host = ChalkCurvatureHost()
        host.dispatch(ChalkCurvatureEvent.Fit(2))
        host.dispatch(ChalkCurvatureEvent.Fit(4))
        assertEquals(0, host.snapshot()["flip"])
        assertEquals(0, host.snapshot()["flipCount"])
    }

    // 第三条单调上升：d1、d2 同为正号，不翻转。
    @Test
    fun `cc14 third monotonic rise no flip`() {
        val host = ChalkCurvatureHost()
        host.dispatch(ChalkCurvatureEvent.Fit(2))
        host.dispatch(ChalkCurvatureEvent.Fit(4))
        host.dispatch(ChalkCurvatureEvent.Fit(6))
        assertEquals(0, host.snapshot()["flip"])
        assertEquals(0, host.snapshot()["flipCount"])
    }

    // 权威基准 [2,4,6,8,7,5]：逐条命中 (flip, flipCount)。
    @Test
    fun `cc14 baseline sequence step by step`() {
        val host = ChalkCurvatureHost()
        val sequence = listOf(2, 4, 6, 8, 7, 5)
        val expected = listOf(
            0 to 0,
            0 to 0,
            0 to 0,
            0 to 0,
            1 to 1,
            0 to 1,
        )
        sequence.forEachIndexed { index, value ->
            host.dispatch(ChalkCurvatureEvent.Fit(value))
            assertEquals(expected[index].first, host.snapshot()["flip"])
            assertEquals(expected[index].second, host.snapshot()["flipCount"])
        }
    }

    // 谷底：先降后升 [8,4,7]，d1=3、d2=-4 符号相反，翻转一次。
    @Test
    fun `cc14 valley down then up flips once`() {
        val host = ChalkCurvatureHost()
        host.dispatch(ChalkCurvatureEvent.Fit(8))
        host.dispatch(ChalkCurvatureEvent.Fit(4))
        host.dispatch(ChalkCurvatureEvent.Fit(7))
        assertEquals(1, host.snapshot()["flip"])
        assertEquals(1, host.snapshot()["flipCount"])
    }

    // 第二次翻转：谷底再接峰谷 [8,4,7,5]，累计翻转 2 次。
    @Test
    fun `cc14 second reversal after peak valley`() {
        val host = ChalkCurvatureHost()
        host.dispatch(ChalkCurvatureEvent.Fit(8))
        host.dispatch(ChalkCurvatureEvent.Fit(4))
        host.dispatch(ChalkCurvatureEvent.Fit(7))
        host.dispatch(ChalkCurvatureEvent.Fit(5))
        assertEquals(1, host.snapshot()["flip"])
        assertEquals(2, host.snapshot()["flipCount"])
    }

    // 翻转计数随多次折返累加：[8,4,7,5,9] 累计 3 次，scoreMilli 7500。
    @Test
    fun `cc14 flip count accumulates across reversals`() {
        val host = ChalkCurvatureHost()
        host.dispatch(ChalkCurvatureEvent.Fit(8))
        host.dispatch(ChalkCurvatureEvent.Fit(4))
        host.dispatch(ChalkCurvatureEvent.Fit(7))
        host.dispatch(ChalkCurvatureEvent.Fit(5))
        host.dispatch(ChalkCurvatureEvent.Fit(9))
        assertEquals(3, host.snapshot()["flipCount"])
        assertEquals(7500, host.snapshot()["scoreMilli"])
    }

    // 计分口径：一次翻转对应 2500 毫秒分。
    @Test
    fun `cc14 score milli equals count times 2500`() {
        val host = ChalkCurvatureHost()
        host.dispatch(ChalkCurvatureEvent.Fit(8))
        host.dispatch(ChalkCurvatureEvent.Fit(4))
        host.dispatch(ChalkCurvatureEvent.Fit(7))
        assertEquals(2500, host.snapshot()["scoreMilli"])
    }

    // 计分截断：五次翻转仍按上限 10000 出分。
    @Test
    fun `cc14 score milli capped at ten thousand`() {
        val host = ChalkCurvatureHost()
        host.dispatch(ChalkCurvatureEvent.Fit(8))
        host.dispatch(ChalkCurvatureEvent.Fit(4))
        host.dispatch(ChalkCurvatureEvent.Fit(7))
        host.dispatch(ChalkCurvatureEvent.Fit(5))
        host.dispatch(ChalkCurvatureEvent.Fit(9))
        host.dispatch(ChalkCurvatureEvent.Fit(3))
        host.dispatch(ChalkCurvatureEvent.Fit(8))
        assertEquals(5, host.snapshot()["flipCount"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 平顶序列：d1=0、d2=0，两侧都非 0 条件不满足，不翻转。
    @Test
    fun `cc14 constant sequence no flip`() {
        val host = ChalkCurvatureHost()
        host.dispatch(ChalkCurvatureEvent.Fit(4))
        host.dispatch(ChalkCurvatureEvent.Fit(4))
        host.dispatch(ChalkCurvatureEvent.Fit(4))
        assertEquals(0, host.snapshot()["flip"])
        assertEquals(0, host.snapshot()["flipCount"])
    }

    // Reset 复原：清窗口与翻转计数；后续上升三样本不继承旧窗口。
    @Test
    fun `cc14 reset clears window and count`() {
        val host = ChalkCurvatureHost()
        host.dispatch(ChalkCurvatureEvent.Fit(2))
        host.dispatch(ChalkCurvatureEvent.Fit(4))
        host.dispatch(ChalkCurvatureEvent.Fit(6))
        host.dispatch(ChalkCurvatureEvent.Fit(8))
        host.dispatch(ChalkCurvatureEvent.Fit(7))
        host.dispatch(ChalkCurvatureEvent.Reset)
        assertEquals(ChalkCurvatureModel(0, 0, 0), host.state())
        assertEquals(0, host.snapshot()["flipCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        host.dispatch(ChalkCurvatureEvent.Fit(1))
        host.dispatch(ChalkCurvatureEvent.Fit(4))
        host.dispatch(ChalkCurvatureEvent.Fit(7))
        assertEquals(0, host.snapshot()["flip"])
        assertEquals(0, host.snapshot()["flipCount"])
    }

    // 空态 Reset 算幂等：success 不加。
    @Test
    fun `cc14 reset on empty is idempotent`() {
        val host = ChalkCurvatureHost()
        host.dispatch(ChalkCurvatureEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 钳制上界：20 钳到 9，计 chalkClampCount，入窗值为 9。
    @Test
    fun `cc14 clamp upper bound counts and clamps value`() {
        val host = ChalkCurvatureHost()
        host.dispatch(ChalkCurvatureEvent.Fit(20))
        assertEquals(9, host.state().chalk)
        assertEquals(9, host.snapshot()["lastValue"])
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
    }

    // 钳制下界：-5 钳到 0，计 chalkClampCount，入窗值为 0。
    @Test
    fun `cc14 clamp lower bound counts and clamps value`() {
        val host = ChalkCurvatureHost()
        host.dispatch(ChalkCurvatureEvent.Fit(-5))
        assertEquals(0, host.state().chalk)
        assertEquals(0, host.snapshot()["lastValue"])
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
    }

    // 钳后值入窗：20→9、9、0，窗口 [9,9,0]，d2=0 不翻转。
    @Test
    fun `cc14 clamped value enters window`() {
        val host = ChalkCurvatureHost()
        host.dispatch(ChalkCurvatureEvent.Fit(20))
        host.dispatch(ChalkCurvatureEvent.Fit(9))
        host.dispatch(ChalkCurvatureEvent.Fit(0))
        assertEquals(0, host.snapshot()["lastValue"])
        assertEquals(0, host.snapshot()["flip"])
        assertEquals(0, host.snapshot()["flipCount"])
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
    }

    // 不变式：eventTotal == successCount + idempotentCount。
    @Test
    fun `cc14 invariant event total equals breakdown`() {
        val host = ChalkCurvatureHost()
        host.dispatch(ChalkCurvatureEvent.Fit(2))
        host.dispatch(ChalkCurvatureEvent.Fit(2))
        host.dispatch(ChalkCurvatureEvent.Fit(-1))
        host.dispatch(ChalkCurvatureEvent.Fit(8))
        host.dispatch(ChalkCurvatureEvent.Fit(7))
        val stats = host.statsSnapshot()
        assertEquals(
            stats["eventTotal"],
            stats["successCount"]!! + stats["idempotentCount"]!!,
        )
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
    }
}
