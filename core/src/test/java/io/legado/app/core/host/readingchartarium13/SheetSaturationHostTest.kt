package io.legado.app.core.host.readingchartarium13

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * readingchartarium13 图册饱和状态机纯 JVM 单测。
 *
 * 判据回源 W634 §C：sheets [0,40]；sampleMilli = sheets*250；
 * sampleMilli == 0 或 == 10000 时 satCount +1；
 * scoreMilli = max(0, 10000 - satCount*1000)；Reset 归零 satCount 与 score。
 * 断言按字段全等比对，改坏即红。
 */
class SheetSaturationHostTest {

    // 空态：样本 0、饱和计数 0、得分满值 10000，事件总数 0，键序固定。
    @Test
    fun `rc13 empty state sample zero sat zero score full`() {
        val host = SheetSaturationHost()
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["satCount"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("sampleMilli", "satCount", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 中间值不归边：sheets 20 样本 5000，不计饱和，得分仍是满值。
    @Test
    fun `rc13 fit middle non boundary no saturation`() {
        val host = SheetSaturationHost()
        host.dispatch(SheetSaturationEvent.Fit(20))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["satCount"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(0, host.statsSnapshot()["sheetsClampCount"])
    }

    // Shift 正常路径：图册量加增量，样本随图册量上升。
    @Test
    fun `rc13 shift normal increases sheets`() {
        val host = SheetSaturationHost()
        host.dispatch(SheetSaturationEvent.Fit(20))
        host.dispatch(SheetSaturationEvent.Shift(8))
        assertEquals(28, host.state().sheets)
        assertEquals(7000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["satCount"])
    }

    // Shift 负增量：图册量回落，不拒绝。
    @Test
    fun `rc13 shift negative decreases sheets`() {
        val host = SheetSaturationHost()
        host.dispatch(SheetSaturationEvent.Fit(30))
        host.dispatch(SheetSaturationEvent.Shift(-12))
        assertEquals(18, host.state().sheets)
        assertEquals(4500, host.snapshot()["sampleMilli"])
    }

    // 钳制上界：增量 99 钳到 40，样本顶满值 10000，计一次饱和。
    @Test
    fun `rc13 clamp upper bound counts saturation`() {
        val host = SheetSaturationHost()
        host.dispatch(SheetSaturationEvent.Shift(99))
        assertEquals(40, host.state().sheets)
        assertEquals(1, host.statsSnapshot()["sheetsClampCount"])
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["satCount"])
    }

    // 钳制下界：负增量钳回 0，样本落 0，计一次饱和。
    @Test
    fun `rc13 clamp lower bound counts saturation`() {
        val host = SheetSaturationHost()
        host.dispatch(SheetSaturationEvent.Fit(40))
        host.dispatch(SheetSaturationEvent.Shift(-99))
        assertEquals(0, host.state().sheets)
        assertEquals(1, host.statsSnapshot()["sheetsClampCount"])
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(2, host.snapshot()["satCount"])
    }

    // 首样本顶满值即计一次饱和，得分降到 9000。
    @Test
    fun `rc13 first sample at full counts saturation once`() {
        val host = SheetSaturationHost()
        host.dispatch(SheetSaturationEvent.Fit(40))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["satCount"])
        assertEquals(9000, host.snapshot()["scoreMilli"])
    }

    // 满值后落 0 再计一次，饱和计数 2，得分 8000。
    @Test
    fun `rc13 drop to zero counts second saturation`() {
        val host = SheetSaturationHost()
        host.dispatch(SheetSaturationEvent.Fit(40))
        host.dispatch(SheetSaturationEvent.Fit(0))
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(2, host.snapshot()["satCount"])
        assertEquals(8000, host.snapshot()["scoreMilli"])
    }

    // 中间值不计饱和：满值计 1 次后落到 sheets 20（样本 5000），计数不增。
    @Test
    fun `rc13 middle sample does not count`() {
        val host = SheetSaturationHost()
        host.dispatch(SheetSaturationEvent.Fit(40))
        host.dispatch(SheetSaturationEvent.Fit(20))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["satCount"])
        assertEquals(9000, host.snapshot()["scoreMilli"])
    }

    // 得分随饱和计数线性下降：满/零交替五次，satCount 5，得分 5000。
    @Test
    fun `rc13 score linear decrease with saturation`() {
        val host = SheetSaturationHost()
        host.dispatch(SheetSaturationEvent.Fit(40))
        host.dispatch(SheetSaturationEvent.Fit(0))
        host.dispatch(SheetSaturationEvent.Fit(40))
        host.dispatch(SheetSaturationEvent.Fit(0))
        host.dispatch(SheetSaturationEvent.Fit(40))
        assertEquals(5, host.snapshot()["satCount"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 饱和计数超过 10：得分截到 0，不再为负。
    @Test
    fun `rc13 score clamps to zero after ten saturations`() {
        val host = SheetSaturationHost()
        repeat(11) { host.dispatch(SheetSaturationEvent.Fit(40)) }
        assertEquals(11, host.snapshot()["satCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // Reset 复原：置高后 Reset，satCount 与 score 一并归零。
    @Test
    fun `rc13 reset zeroes sat count and score`() {
        val host = SheetSaturationHost()
        host.dispatch(SheetSaturationEvent.Fit(40))
        host.dispatch(SheetSaturationEvent.Reset)
        assertEquals(0, host.state().sheets)
        assertEquals(0, host.snapshot()["satCount"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 基准序列：40 → 0 → 20 → 40，逐条命中 (sampleMilli, satCount, scoreMilli)。
    @Test
    fun `rc13 baseline sequence matches authoritative tuples`() {
        val host = SheetSaturationHost()
        host.dispatch(SheetSaturationEvent.Fit(40))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["satCount"])
        assertEquals(9000, host.snapshot()["scoreMilli"])
        host.dispatch(SheetSaturationEvent.Fit(0))
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(2, host.snapshot()["satCount"])
        assertEquals(8000, host.snapshot()["scoreMilli"])
        host.dispatch(SheetSaturationEvent.Fit(20))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(2, host.snapshot()["satCount"])
        assertEquals(8000, host.snapshot()["scoreMilli"])
        host.dispatch(SheetSaturationEvent.Fit(40))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(3, host.snapshot()["satCount"])
        assertEquals(7000, host.snapshot()["scoreMilli"])
    }

    // 上界钳制后用钳后值算样本：99 钳到 40，样本 10000。
    @Test
    fun `rc13 clamp upper sample from clamped value`() {
        val host = SheetSaturationHost()
        host.dispatch(SheetSaturationEvent.Fit(99))
        assertEquals(40, host.state().sheets)
        assertEquals(1, host.statsSnapshot()["sheetsClampCount"])
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["satCount"])
    }

    // 下界钳到 0 同样计饱和：负入参钳 0，样本落边。
    @Test
    fun `rc13 clamp down to zero counts saturation`() {
        val host = SheetSaturationHost()
        host.dispatch(SheetSaturationEvent.Fit(-7))
        assertEquals(0, host.state().sheets)
        assertEquals(1, host.statsSnapshot()["sheetsClampCount"])
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["satCount"])
    }

    // 不变式：eventTotal == success + idempotent（无拒绝路径）。
    @Test
    fun `rc13 invariant event total equals breakdown`() {
        val host = SheetSaturationHost()
        host.dispatch(SheetSaturationEvent.Fit(20))
        host.dispatch(SheetSaturationEvent.Shift(0))
        host.dispatch(SheetSaturationEvent.Shift(8))
        host.dispatch(SheetSaturationEvent.Fit(-5))
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!!,
        )
    }

    // 快照键序与状态全等：sheets 14，样本 3500，状态等于新构造实例。
    @Test
    fun `rc13 snapshot keys and state equality`() {
        val host = SheetSaturationHost()
        host.dispatch(SheetSaturationEvent.Fit(14))
        assertEquals(SheetSaturationModel(14), host.state())
        assertEquals(3500, host.snapshot()["sampleMilli"])
        assertEquals(
            listOf("sampleMilli", "satCount", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 连续多事件终态：16 → +12 = 28 → -8 = 20，样本 5000，未触边不计饱和。
    @Test
    fun `rc13 multi event final state and sample`() {
        val host = SheetSaturationHost()
        host.dispatch(SheetSaturationEvent.Fit(16))
        host.dispatch(SheetSaturationEvent.Shift(12))
        host.dispatch(SheetSaturationEvent.Shift(-8))
        assertEquals(20, host.state().sheets)
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["satCount"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }
}
