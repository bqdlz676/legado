package io.legado.app.core.host.inkpalegreen13

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * inkpalegreen13 粉笔饱和状态机纯 JVM 单测。
 *
 * 判据回源 W634 §B：chalk [0,10]；sampleMilli = chalk*1000；
 * sampleMilli == 0 或 == 10000 时 satCount +1；
 * scoreMilli = max(0, 10000 - satCount*1000)；Reset 归零 satCount 与 score。
 * 断言按字段全等比对，改坏即红。
 */
class ChalkSaturationHostTest {

    // 空态：样本 0、饱和计数 0、得分满值 10000，事件总数 0，键序固定。
    @Test
    fun `pg13 empty state sample zero sat zero score full`() {
        val host = ChalkSaturationHost()
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["satCount"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("sampleMilli", "satCount", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 中间值不归边：chalk 5 样本 5000，不计饱和，得分仍是满值。
    @Test
    fun `pg13 fit middle non boundary no saturation`() {
        val host = ChalkSaturationHost()
        host.dispatch(ChalkSaturationEvent.Fit(5))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["satCount"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(0, host.statsSnapshot()["chalkClampCount"])
    }

    // Shift 正常路径：粉笔量加增量，样本随粉笔量上升。
    @Test
    fun `pg13 shift normal increases chalk`() {
        val host = ChalkSaturationHost()
        host.dispatch(ChalkSaturationEvent.Fit(5))
        host.dispatch(ChalkSaturationEvent.Shift(3))
        assertEquals(8, host.state().chalk)
        assertEquals(8000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["satCount"])
    }

    // Shift 负增量：粉笔量回落，不拒绝。
    @Test
    fun `pg13 shift negative decreases chalk`() {
        val host = ChalkSaturationHost()
        host.dispatch(ChalkSaturationEvent.Fit(9))
        host.dispatch(ChalkSaturationEvent.Shift(-4))
        assertEquals(5, host.state().chalk)
        assertEquals(5000, host.snapshot()["sampleMilli"])
    }

    // 钳制上界：增量 99 钳到 10，样本顶满值 10000，计一次饱和。
    @Test
    fun `pg13 clamp upper bound counts saturation`() {
        val host = ChalkSaturationHost()
        host.dispatch(ChalkSaturationEvent.Shift(99))
        assertEquals(10, host.state().chalk)
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["satCount"])
    }

    // 钳制下界：负增量钳回 0，样本落 0，计一次饱和。
    @Test
    fun `pg13 clamp lower bound counts saturation`() {
        val host = ChalkSaturationHost()
        host.dispatch(ChalkSaturationEvent.Fit(10))
        host.dispatch(ChalkSaturationEvent.Shift(-99))
        assertEquals(0, host.state().chalk)
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(2, host.snapshot()["satCount"])
    }

    // 首样本顶满值即计一次饱和，得分降到 9000。
    @Test
    fun `pg13 first sample at full counts saturation once`() {
        val host = ChalkSaturationHost()
        host.dispatch(ChalkSaturationEvent.Fit(10))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["satCount"])
        assertEquals(9000, host.snapshot()["scoreMilli"])
    }

    // 满值后落 0 再计一次，饱和计数 2，得分 8000。
    @Test
    fun `pg13 drop to zero counts second saturation`() {
        val host = ChalkSaturationHost()
        host.dispatch(ChalkSaturationEvent.Fit(10))
        host.dispatch(ChalkSaturationEvent.Fit(0))
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(2, host.snapshot()["satCount"])
        assertEquals(8000, host.snapshot()["scoreMilli"])
    }

    // 中间值不计饱和：满值计 1 次后落到 chalk 5（样本 5000），计数不增。
    @Test
    fun `pg13 middle sample does not count`() {
        val host = ChalkSaturationHost()
        host.dispatch(ChalkSaturationEvent.Fit(10))
        host.dispatch(ChalkSaturationEvent.Fit(5))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["satCount"])
        assertEquals(9000, host.snapshot()["scoreMilli"])
    }

    // 得分随饱和计数线性下降：满/零交替五次，satCount 5，得分 5000。
    @Test
    fun `pg13 score linear decrease with saturation`() {
        val host = ChalkSaturationHost()
        host.dispatch(ChalkSaturationEvent.Fit(10))
        host.dispatch(ChalkSaturationEvent.Fit(0))
        host.dispatch(ChalkSaturationEvent.Fit(10))
        host.dispatch(ChalkSaturationEvent.Fit(0))
        host.dispatch(ChalkSaturationEvent.Fit(10))
        assertEquals(5, host.snapshot()["satCount"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 饱和计数超过 10：得分截到 0，不再为负。
    @Test
    fun `pg13 score clamps to zero after ten saturations`() {
        val host = ChalkSaturationHost()
        repeat(11) { host.dispatch(ChalkSaturationEvent.Fit(10)) }
        assertEquals(11, host.snapshot()["satCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // Reset 复原：置高后 Reset，satCount 与 score 一并归零。
    @Test
    fun `pg13 reset zeroes sat count and score`() {
        val host = ChalkSaturationHost()
        host.dispatch(ChalkSaturationEvent.Fit(10))
        host.dispatch(ChalkSaturationEvent.Reset)
        assertEquals(0, host.state().chalk)
        assertEquals(0, host.snapshot()["satCount"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }

    // 基准序列：10 → 0 → 5 → 10，逐条命中 (sampleMilli, satCount, scoreMilli)。
    @Test
    fun `pg13 baseline sequence matches authoritative tuples`() {
        val host = ChalkSaturationHost()
        host.dispatch(ChalkSaturationEvent.Fit(10))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["satCount"])
        assertEquals(9000, host.snapshot()["scoreMilli"])
        host.dispatch(ChalkSaturationEvent.Fit(0))
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(2, host.snapshot()["satCount"])
        assertEquals(8000, host.snapshot()["scoreMilli"])
        host.dispatch(ChalkSaturationEvent.Fit(5))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(2, host.snapshot()["satCount"])
        assertEquals(8000, host.snapshot()["scoreMilli"])
        host.dispatch(ChalkSaturationEvent.Fit(10))
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(3, host.snapshot()["satCount"])
        assertEquals(7000, host.snapshot()["scoreMilli"])
    }

    // 上界钳制后用钳后值算样本：99 钳到 10，样本 10000。
    @Test
    fun `pg13 clamp upper sample from clamped value`() {
        val host = ChalkSaturationHost()
        host.dispatch(ChalkSaturationEvent.Fit(99))
        assertEquals(10, host.state().chalk)
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["satCount"])
    }

    // 下界钳到 0 同样计饱和：负入参钳 0，样本落边。
    @Test
    fun `pg13 clamp down to zero counts saturation`() {
        val host = ChalkSaturationHost()
        host.dispatch(ChalkSaturationEvent.Fit(-3))
        assertEquals(0, host.state().chalk)
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(1, host.snapshot()["satCount"])
    }

    // 不变式：eventTotal == success + idempotent（无拒绝路径）。
    @Test
    fun `pg13 invariant event total equals breakdown`() {
        val host = ChalkSaturationHost()
        host.dispatch(ChalkSaturationEvent.Fit(5))
        host.dispatch(ChalkSaturationEvent.Shift(0))
        host.dispatch(ChalkSaturationEvent.Shift(3))
        host.dispatch(ChalkSaturationEvent.Fit(-2))
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!!,
        )
    }

    // 快照键序与状态全等：chalk 7，样本 7000，状态等于新构造实例。
    @Test
    fun `pg13 snapshot keys and state equality`() {
        val host = ChalkSaturationHost()
        host.dispatch(ChalkSaturationEvent.Fit(7))
        assertEquals(ChalkSaturationModel(7), host.state())
        assertEquals(7000, host.snapshot()["sampleMilli"])
        assertEquals(
            listOf("sampleMilli", "satCount", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 连续多事件终态：4 → +3 = 7 → -2 = 5，样本 5000，未触边不计饱和。
    @Test
    fun `pg13 multi event final state and sample`() {
        val host = ChalkSaturationHost()
        host.dispatch(ChalkSaturationEvent.Fit(4))
        host.dispatch(ChalkSaturationEvent.Shift(3))
        host.dispatch(ChalkSaturationEvent.Shift(-2))
        assertEquals(5, host.state().chalk)
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["satCount"])
        assertEquals(10000, host.snapshot()["scoreMilli"])
    }
}
