package io.legado.app.core.host.shelfmeniscus13

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * shelfmeniscus13 曲率翻转状态机纯 JVM 单测。
 *
 * 判据回源 W635 §A：span [0,20]；窗口保留最近 3 条样本，
 * 凑够 3 条时 d1 = 最新-次新、d2 = 次新-最旧，符号相反且都非 0 记一次翻转；
 * scoreMilli = min(10000, flipCount * 2500)。
 * 断言按字段全等比对，改坏即红。
 */
class SpanCurvatureHostTest {

    // 空态：lastValue 0、flip 0、flipCount 0、scoreMilli 0，事件总数 0。
    @Test
    fun `sc13 empty state zero and keys`() {
        val host = SpanCurvatureHost()
        assertEquals(0, host.snapshot()["lastValue"])
        assertEquals(0, host.snapshot()["flip"])
        assertEquals(0, host.snapshot()["flipCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 快照键序：lastValue、flip、flipCount、scoreMilli。
    @Test
    fun `sc13 snapshot key order`() {
        val host = SpanCurvatureHost()
        assertEquals(
            listOf("lastValue", "flip", "flipCount", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 首条样本：窗口不足 3 条，不产生翻转。
    @Test
    fun `sc13 first sample no flip`() {
        val host = SpanCurvatureHost()
        host.dispatch(SpanCurvatureEvent.Fit(4))
        assertEquals(4, host.snapshot()["lastValue"])
        assertEquals(0, host.snapshot()["flip"])
        assertEquals(0, host.snapshot()["flipCount"])
    }

    // 第二条样本：窗口仍不足 3 条，不产生翻转。
    @Test
    fun `sc13 second sample no flip`() {
        val host = SpanCurvatureHost()
        host.dispatch(SpanCurvatureEvent.Fit(4))
        host.dispatch(SpanCurvatureEvent.Fit(8))
        assertEquals(0, host.snapshot()["flip"])
        assertEquals(0, host.snapshot()["flipCount"])
    }

    // 第三条单调上升：d1、d2 同为正号，不翻转。
    @Test
    fun `sc13 third monotonic rise no flip`() {
        val host = SpanCurvatureHost()
        host.dispatch(SpanCurvatureEvent.Fit(4))
        host.dispatch(SpanCurvatureEvent.Fit(8))
        host.dispatch(SpanCurvatureEvent.Fit(12))
        assertEquals(0, host.snapshot()["flip"])
        assertEquals(0, host.snapshot()["flipCount"])
    }

    // 权威基准 [4,8,12,16,14,10]：逐条命中 (flip, flipCount)。
    @Test
    fun `sc13 baseline sequence step by step`() {
        val host = SpanCurvatureHost()
        val sequence = listOf(4, 8, 12, 16, 14, 10)
        val expected = listOf(
            0 to 0,
            0 to 0,
            0 to 0,
            0 to 0,
            1 to 1,
            0 to 1,
        )
        sequence.forEachIndexed { index, value ->
            host.dispatch(SpanCurvatureEvent.Fit(value))
            assertEquals(expected[index].first, host.snapshot()["flip"])
            assertEquals(expected[index].second, host.snapshot()["flipCount"])
        }
    }

    // 谷底：先降后升 [10,6,9]，d1=3、d2=-4 符号相反，翻转一次。
    @Test
    fun `sc13 valley down then up flips once`() {
        val host = SpanCurvatureHost()
        host.dispatch(SpanCurvatureEvent.Fit(10))
        host.dispatch(SpanCurvatureEvent.Fit(6))
        host.dispatch(SpanCurvatureEvent.Fit(9))
        assertEquals(1, host.snapshot()["flip"])
        assertEquals(1, host.snapshot()["flipCount"])
    }

    // 第二次翻转：谷底再接峰谷 [10,6,9,7]，累计翻转 2 次。
    @Test
    fun `sc13 second reversal after peak valley`() {
        val host = SpanCurvatureHost()
        host.dispatch(SpanCurvatureEvent.Fit(10))
        host.dispatch(SpanCurvatureEvent.Fit(6))
        host.dispatch(SpanCurvatureEvent.Fit(9))
        host.dispatch(SpanCurvatureEvent.Fit(7))
        assertEquals(1, host.snapshot()["flip"])
        assertEquals(2, host.snapshot()["flipCount"])
    }

    // 翻转计数随多次折返累加：[10,6,9,7,11] 累计 3 次，scoreMilli 7500。
    @Test
    fun `sc13 flip count accumulates across reversals`() {
        val host = SpanCurvatureHost()
        host.dispatch(SpanCurvatureEvent.Fit(10))
        host.dispatch(SpanCurvatureEvent.Fit(6))
        host.dispatch(SpanCurvatureEvent.Fit(9))
        host.dispatch(SpanCurvatureEvent.Fit(7))
        host.dispatch(SpanCurvatureEvent.Fit(11))
        assertEquals(3, host.snapshot()["flipCount"])
        assertEquals(7500, host.snapshot()["scoreMilli"])
    }

    // 计分口径：一次翻转对应 2500 毫秒分。
    @Test
    fun `sc13 score milli equals count times 2500`() {
        val host = SpanCurvatureHost()
        host.dispatch(SpanCurvatureEvent.Fit(10))
        host.dispatch(SpanCurvatureEvent.Fit(6))
        host.dispatch(SpanCurvatureEvent.Fit(9))
        assertEquals(2500, host.snapshot()["scoreMilli"])
    }

    // 计分截断：五次翻转仍按上限 10000 出分。
    @Test
    fun `sc13 score milli capped at ten thousand`() {
        val host = SpanCurvatureHost()
        host.dispatch(SpanCurvatureEvent.Fit(10))
        host.dispatch(SpanCurvatureEvent.Fit(6))
        host.dispatch(SpanCurvatureEvent.Fit(9))
        host.dispatch(SpanCurvatureEvent.Fit(7))
        host.dispatch(SpanCurvatureEvent.Fit(11))
        host.dispatch(SpanCurvatureEvent.Fit(8))
        host.dispatch(SpanCurvatureEvent.Fit(12))
        assertEquals(5, host.snapshot()["flipCount"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 平顶序列：d1=0、d2=0，两侧都非 0 条件不满足，不翻转。
    @Test
    fun `sc13 constant sequence no flip`() {
        val host = SpanCurvatureHost()
        host.dispatch(SpanCurvatureEvent.Fit(5))
        host.dispatch(SpanCurvatureEvent.Fit(5))
        host.dispatch(SpanCurvatureEvent.Fit(5))
        assertEquals(0, host.snapshot()["flip"])
        assertEquals(0, host.snapshot()["flipCount"])
    }

    // Reset 复原：清窗口与翻转计数；后续上升三样本不继承旧窗口。
    @Test
    fun `sc13 reset clears window and count`() {
        val host = SpanCurvatureHost()
        host.dispatch(SpanCurvatureEvent.Fit(4))
        host.dispatch(SpanCurvatureEvent.Fit(8))
        host.dispatch(SpanCurvatureEvent.Fit(12))
        host.dispatch(SpanCurvatureEvent.Fit(16))
        host.dispatch(SpanCurvatureEvent.Fit(14))
        host.dispatch(SpanCurvatureEvent.Reset)
        assertEquals(SpanCurvatureModel(0, 0, 0), host.state())
        assertEquals(0, host.snapshot()["flipCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        host.dispatch(SpanCurvatureEvent.Fit(5))
        host.dispatch(SpanCurvatureEvent.Fit(10))
        host.dispatch(SpanCurvatureEvent.Fit(15))
        assertEquals(0, host.snapshot()["flip"])
        assertEquals(0, host.snapshot()["flipCount"])
    }

    // 空态 Reset 算幂等：success 不加。
    @Test
    fun `sc13 reset on empty is idempotent`() {
        val host = SpanCurvatureHost()
        host.dispatch(SpanCurvatureEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 钳制上界：25 钳到 20，计 spanClampCount，入窗值为 20。
    @Test
    fun `sc13 clamp upper bound counts and clamps value`() {
        val host = SpanCurvatureHost()
        host.dispatch(SpanCurvatureEvent.Fit(25))
        assertEquals(20, host.state().span)
        assertEquals(20, host.snapshot()["lastValue"])
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
    }

    // 钳制下界：-3 钳到 0，计 spanClampCount，入窗值为 0。
    @Test
    fun `sc13 clamp lower bound counts and clamps value`() {
        val host = SpanCurvatureHost()
        host.dispatch(SpanCurvatureEvent.Fit(-3))
        assertEquals(0, host.state().span)
        assertEquals(0, host.snapshot()["lastValue"])
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
    }

    // 钳后值入窗：25→20、20、0，窗口 [20,20,0]，d2=0 不翻转。
    @Test
    fun `sc13 clamped value enters window`() {
        val host = SpanCurvatureHost()
        host.dispatch(SpanCurvatureEvent.Fit(25))
        host.dispatch(SpanCurvatureEvent.Fit(20))
        host.dispatch(SpanCurvatureEvent.Fit(0))
        assertEquals(0, host.snapshot()["lastValue"])
        assertEquals(0, host.snapshot()["flip"])
        assertEquals(0, host.snapshot()["flipCount"])
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
    }

    // 不变式：eventTotal == successCount + idempotentCount。
    @Test
    fun `sc13 invariant event total equals breakdown`() {
        val host = SpanCurvatureHost()
        host.dispatch(SpanCurvatureEvent.Fit(4))
        host.dispatch(SpanCurvatureEvent.Fit(4))
        host.dispatch(SpanCurvatureEvent.Fit(-1))
        host.dispatch(SpanCurvatureEvent.Fit(16))
        host.dispatch(SpanCurvatureEvent.Fit(14))
        val stats = host.statsSnapshot()
        assertEquals(
            stats["eventTotal"],
            stats["successCount"]!! + stats["idempotentCount"]!!,
        )
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
    }
}
