package io.legado.app.core.host.shelfmeniscus12

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shelfmeniscus12 跨距饱和状态机纯 JVM 单测。
 *
 * 判据回源 W634 §A：span [0,20]；sampleMilli = round(10000.0*span/20.0)；
 * sampleMilli == 0 或 == 10000 时 satCount +1；
 * scoreMilli = max(0, 10000 - satCount*1000)；Reset 归零 satCount 与 score。
 * 断言按字段全等比对，改坏即红。
 */
class SpanSaturationHostTest {

    // 空态：样本 0、饱和计数 0、得分满值 10000，事件总数 0，键序固定。
    @Test
    fun `sm12 empty state sample zero sat zero score full`() {
        val host = SpanSaturationHost()
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["satCount"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("sampleMilli", "satCount", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 中间值不归边：span 5 样本 2500，不计饱和，得分仍是满值。
    @Test
    fun `sm12 fit middle non boundary no saturation`() {
        val host = SpanSaturationHost()
        host.dispatch(SpanSaturationEvent.Fit(5))
        assertEquals(2500, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["satCount"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(0, host.statsSnapshot()["spanClampCount"])
    }

    // Shift 正常路径：跨距加增量，样本随跨距上升。
    @Test
    fun `sm12 shift normal increases span`() {
        val host = SpanSaturationHost()
        host.dispatch(SpanSaturationEvent.Fit(5))
        host.dispatch(SpanSaturationEvent.Shift(4))
        assertEquals(9, host.state().span)
        assertEquals(4500, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["satCount"])
    }

    // Shift 负增量：跨距回落，不拒绝。
    @Test
    fun `sm12 shift negative decreases span`() {
        val host = SpanSaturationHost()
        host.dispatch(SpanSaturationEvent.Fit(15))
        host.dispatch(SpanSaturationEvent.Shift(-6))
        assertEquals(9, host.state().span)
        assertEquals(4500, host.snapshot()["sampleMilli"])
    }

    // 钳制上界：增量 200 钳到 20，样本顶满值 10000，计一次饱和。
    @Test
    fun `sm12 clamp upper bound counts saturation`() {
        val host = SpanSaturationHost()
        host.dispatch(SpanSaturationEvent.Shift(200))
        assertEquals(20, host.state().span)
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["satCount"])
    }

    // 钳制下界：负增量钳回 0，样本落 0，计一次饱和。
    @Test
    fun `sm12 clamp lower bound counts saturation`() {
        val host = SpanSaturationHost()
        host.dispatch(SpanSaturationEvent.Fit(20))
        host.dispatch(SpanSaturationEvent.Shift(-200))
        assertEquals(0, host.state().span)
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(2, host.snapshot()["satCount"])
    }

    // 首样本顶满值即计一次饱和，得分降到 9000。
    @Test
    fun `sm12 first sample at full counts saturation once`() {
        val host = SpanSaturationHost()
        host.dispatch(SpanSaturationEvent.Fit(20))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["satCount"])
        assertEquals(9000, host.snapshot()["scoreMilli"])
    }

    // 满值后落 0 再计一次，饱和计数 2，得分 8000。
    @Test
    fun `sm12 drop to zero counts second saturation`() {
        val host = SpanSaturationHost()
        host.dispatch(SpanSaturationEvent.Fit(20))
        host.dispatch(SpanSaturationEvent.Fit(0))
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(2, host.snapshot()["satCount"])
        assertEquals(8000, host.snapshot()["scoreMilli"])
    }

    // 中间值不计饱和：满值计 1 次后落到 span 10（样本 5000），计数不增。
    @Test
    fun `sm12 middle sample does not count`() {
        val host = SpanSaturationHost()
        host.dispatch(SpanSaturationEvent.Fit(20))
        host.dispatch(SpanSaturationEvent.Fit(10))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["satCount"])
        assertEquals(9000, host.snapshot()["scoreMilli"])
    }

    // 得分随饱和计数线性下降：满/零交替五次，satCount 5，得分 5000。
    @Test
    fun `sm12 score linear decrease with saturation`() {
        val host = SpanSaturationHost()
        host.dispatch(SpanSaturationEvent.Fit(20))
        host.dispatch(SpanSaturationEvent.Fit(0))
        host.dispatch(SpanSaturationEvent.Fit(20))
        host.dispatch(SpanSaturationEvent.Fit(0))
        host.dispatch(SpanSaturationEvent.Fit(20))
        assertEquals(5, host.snapshot()["satCount"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 饱和计数超过 10：得分截到 0，不再为负。
    @Test
    fun `sm12 score clamps to zero after ten saturations`() {
        val host = SpanSaturationHost()
        repeat(11) { host.dispatch(SpanSaturationEvent.Fit(20)) }
        assertEquals(11, host.snapshot()["satCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // Reset 复原：置高后 Reset，satCount 与 score 一并归零。
    @Test
    fun `sm12 reset zeroes sat count and score`() {
        val host = SpanSaturationHost()
        host.dispatch(SpanSaturationEvent.Fit(20))
        host.dispatch(SpanSaturationEvent.Reset)
        assertEquals(0, host.state().span)
        assertEquals(0, host.snapshot()["satCount"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 基准序列：20 → 0 → 10 → 0，逐条命中 (sampleMilli, satCount, scoreMilli)。
    @Test
    fun `sm12 baseline sequence matches authoritative tuples`() {
        val host = SpanSaturationHost()
        host.dispatch(SpanSaturationEvent.Fit(20))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["satCount"])
        assertEquals(9000, host.snapshot()["scoreMilli"])
        host.dispatch(SpanSaturationEvent.Fit(0))
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(2, host.snapshot()["satCount"])
        assertEquals(8000, host.snapshot()["scoreMilli"])
        host.dispatch(SpanSaturationEvent.Fit(10))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(2, host.snapshot()["satCount"])
        assertEquals(8000, host.snapshot()["scoreMilli"])
        host.dispatch(SpanSaturationEvent.Fit(0))
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(3, host.snapshot()["satCount"])
        assertEquals(7000, host.snapshot()["scoreMilli"])
    }

    // 上界钳制后用钳后值算样本：200 钳到 20，样本 10000。
    @Test
    fun `sm12 clamp upper sample from clamped value`() {
        val host = SpanSaturationHost()
        host.dispatch(SpanSaturationEvent.Fit(200))
        assertEquals(20, host.state().span)
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["satCount"])
    }

    // 下界钳到 0 同样计饱和：负入参钳 0，样本落边。
    @Test
    fun `sm12 clamp down to zero counts saturation`() {
        val host = SpanSaturationHost()
        host.dispatch(SpanSaturationEvent.Fit(-7))
        assertEquals(0, host.state().span)
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["satCount"])
    }

    // 不变式：eventTotal == success + idempotent（无拒绝路径）。
    @Test
    fun `sm12 invariant event total equals breakdown`() {
        val host = SpanSaturationHost()
        host.dispatch(SpanSaturationEvent.Fit(5))
        host.dispatch(SpanSaturationEvent.Shift(0))
        host.dispatch(SpanSaturationEvent.Shift(4))
        host.dispatch(SpanSaturationEvent.Fit(-3))
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!!,
        )
    }

    // 快照键序与状态全等：span 7，样本 3500，状态等于新构造实例。
    @Test
    fun `sm12 snapshot keys and state equality`() {
        val host = SpanSaturationHost()
        host.dispatch(SpanSaturationEvent.Fit(7))
        assertEquals(SpanSaturationModel(7), host.state())
        assertEquals(3500, host.snapshot()["sampleMilli"])
        assertEquals(
            listOf("sampleMilli", "satCount", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 连续多事件终态：8 → +6 = 14 → -4 = 10，样本 5000，未触边不计饱和。
    @Test
    fun `sm12 multi event final state and sample`() {
        val host = SpanSaturationHost()
        host.dispatch(SpanSaturationEvent.Fit(8))
        host.dispatch(SpanSaturationEvent.Shift(6))
        host.dispatch(SpanSaturationEvent.Shift(-4))
        assertEquals(10, host.state().span)
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["satCount"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }
}
