package io.legado.app.core.host.inkpalegreen8

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * inkpalegreen8 粉痕闭区间命中率状态机纯 JVM 单测。
 *
 * 判据回源 W624 §B：chalk 域 [0, 9]，命中闭区间 [2, 5]（含两端）；
 * 命中 inBandCount+1、streakIn+1、streakOut=0；不命中 outCount+1、streakOut+1、streakIn=0；
 * ratioMilli = round(10000.0 * inBandCount / 总数)，总数 0 取 0；scoreMilli = ratioMilli。
 * 断言按字段全等比对，改坏即红。
 */
class ChalkBandRatioHostTest {

    private fun assertTuple(
        host: ChalkBandRatioHost,
        inBand: Int,
        out: Int,
        ratio: Int,
        streakIn: Int,
        streakOut: Int,
    ) {
        val s = host.snapshot()
        assertEquals(inBand, s["inBandCount"])
        assertEquals(out, s["outCount"])
        assertEquals(ratio, s["ratioMilli"])
        assertEquals(streakIn, s["streakIn"])
        assertEquals(streakOut, s["streakOut"])
        assertEquals(ratio, s["scoreMilli"])
    }

    // 空态：六个键全零，键序固定。
    @Test
    fun `ig8 empty state zero and keys`() {
        val host = ChalkBandRatioHost()
        assertTuple(host, 0, 0, 0, 0, 0)
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(0, host.statsSnapshot()["chalkClampCount"])
    }

    // 下界边界命中：2 含在闭区间内，记命中，streakIn=1。
    @Test
    fun `ig8 lower band boundary hit`() {
        val host = ChalkBandRatioHost()
        host.dispatch(ChalkBandRatioEvent.Push(2))
        assertTuple(host, 1, 0, 10000, 1, 0)
        assertEquals(2, host.state().chalk)
    }

    // 上界边界命中：5 含在闭区间内，记命中，streakIn=1。
    @Test
    fun `ig8 upper band boundary hit`() {
        val host = ChalkBandRatioHost()
        host.dispatch(ChalkBandRatioEvent.Push(5))
        assertTuple(host, 1, 0, 10000, 1, 0)
        assertEquals(5, host.state().chalk)
    }

    // 区间上方域内值：6 超出 5，记不命中，streakOut=1。
    @Test
    fun `ig8 above band within domain miss`() {
        val host = ChalkBandRatioHost()
        host.dispatch(ChalkBandRatioEvent.Push(6))
        assertTuple(host, 0, 1, 0, 0, 1)
    }

    // 区间下方域内值：1 低于 2，记不命中，streakOut=1。
    @Test
    fun `ig8 below band within domain miss`() {
        val host = ChalkBandRatioHost()
        host.dispatch(ChalkBandRatioEvent.Push(1))
        assertTuple(host, 0, 1, 0, 0, 1)
    }

    // 越上界钳制：20 钳到 9，计 chalkClampCount，钳制值不算命中。
    @Test
    fun `ig8 clamp upper domain`() {
        val host = ChalkBandRatioHost()
        host.dispatch(ChalkBandRatioEvent.Push(20))
        assertEquals(9, host.state().chalk)
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
        assertTuple(host, 0, 1, 0, 0, 1)
    }

    // 越下界钳制：-3 钳到 0，计 chalkClampCount，按不命中入账。
    @Test
    fun `ig8 clamp lower domain`() {
        val host = ChalkBandRatioHost()
        host.dispatch(ChalkBandRatioEvent.Push(-3))
        assertEquals(0, host.state().chalk)
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
        assertTuple(host, 0, 1, 0, 0, 1)
    }

    // 连续命中：5、4 连中，streakIn 累到 2，streakOut 保持 0。
    @Test
    fun `ig8 consecutive hits streak in`() {
        val host = ChalkBandRatioHost()
        host.dispatch(ChalkBandRatioEvent.Push(5))
        host.dispatch(ChalkBandRatioEvent.Push(4))
        assertTuple(host, 2, 0, 10000, 2, 0)
    }

    // 连续不命中：9、9 连失，streakOut 累到 2，ratio 为 0。
    @Test
    fun `ig8 consecutive misses streak out`() {
        val host = ChalkBandRatioHost()
        host.dispatch(ChalkBandRatioEvent.Push(9))
        host.dispatch(ChalkBandRatioEvent.Push(9))
        assertTuple(host, 0, 2, 0, 0, 2)
    }

    // 连续段交替：5 中 → 1 失 → 4 中，streakIn=1、streakOut=0，命中段重新起算。
    @Test
    fun `ig8 alternating streak resets`() {
        val host = ChalkBandRatioHost()
        host.dispatch(ChalkBandRatioEvent.Push(5))
        host.dispatch(ChalkBandRatioEvent.Push(1))
        host.dispatch(ChalkBandRatioEvent.Push(4))
        assertTuple(host, 2, 1, 6667, 1, 0)
    }

    // 全不命中：7、8、9 全部落区间外，ratioMilli 为 0。
    @Test
    fun `ig8 all miss ratio zero`() {
        val host = ChalkBandRatioHost()
        host.dispatch(ChalkBandRatioEvent.Push(7))
        host.dispatch(ChalkBandRatioEvent.Push(8))
        host.dispatch(ChalkBandRatioEvent.Push(9))
        assertTuple(host, 0, 3, 0, 0, 3)
    }

    // 基准主序列 [5,1,4,7,2]：逐步比对计数、千分比与连续段演化。
    @Test
    fun `ig8 baseline main sequence`() {
        val host = ChalkBandRatioHost()
        host.dispatch(ChalkBandRatioEvent.Push(5))
        assertTuple(host, 1, 0, 10000, 1, 0)
        host.dispatch(ChalkBandRatioEvent.Push(1))
        assertTuple(host, 1, 1, 5000, 0, 1)
        host.dispatch(ChalkBandRatioEvent.Push(4))
        assertTuple(host, 2, 1, 6667, 1, 0)
        host.dispatch(ChalkBandRatioEvent.Push(7))
        assertTuple(host, 2, 2, 5000, 0, 1)
        host.dispatch(ChalkBandRatioEvent.Push(2))
        assertTuple(host, 3, 2, 6000, 1, 0)
    }

    // 基准尾序列 [9,9]：空态起算，两步全失，ratio 始终 0。
    @Test
    fun `ig8 baseline tail sequence`() {
        val host = ChalkBandRatioHost()
        host.dispatch(ChalkBandRatioEvent.Push(9))
        assertTuple(host, 0, 1, 0, 0, 1)
        host.dispatch(ChalkBandRatioEvent.Push(9))
        assertTuple(host, 0, 2, 0, 0, 2)
    }

    // scoreMilli 与 ratioMilli 同值：混合序列后两者逐字段相等。
    @Test
    fun `ig8 score milli equals ratio milli`() {
        val host = ChalkBandRatioHost()
        host.dispatch(ChalkBandRatioEvent.Push(5))
        host.dispatch(ChalkBandRatioEvent.Push(1))
        host.dispatch(ChalkBandRatioEvent.Push(4))
        assertEquals(host.snapshot()["ratioMilli"], host.snapshot()["scoreMilli"])
        assertEquals(6667, host.snapshot()["scoreMilli"])
    }

    // 快照键序：命中数、不命中数、ratio、命中连续段、不命中连续段、score。
    @Test
    fun `ig8 snapshot keys order`() {
        val host = ChalkBandRatioHost()
        assertEquals(
            listOf("inBandCount", "outCount", "ratioMilli", "streakIn", "streakOut", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 钳制计数累加：先越上界再越下界，chalkClampCount 累到 2。
    @Test
    fun `ig8 clamp count accumulates`() {
        val host = ChalkBandRatioHost()
        host.dispatch(ChalkBandRatioEvent.Push(20))
        host.dispatch(ChalkBandRatioEvent.Push(-1))
        assertEquals(2, host.statsSnapshot()["chalkClampCount"])
        assertEquals(2, host.statsSnapshot()["eventTotal"])
    }

    // reset 全清：混合投递后 Reset，两个计数与两个连续段全部归零，读数回零。
    @Test
    fun `ig8 reset clears all`() {
        val host = ChalkBandRatioHost()
        host.dispatch(ChalkBandRatioEvent.Push(5))
        host.dispatch(ChalkBandRatioEvent.Push(1))
        host.dispatch(ChalkBandRatioEvent.Push(7))
        host.dispatch(ChalkBandRatioEvent.Reset)
        assertTuple(host, 0, 0, 0, 0, 0)
        assertEquals(0, host.state().chalk)
    }

    // 不变式：eventTotal 恒等于命中数加不命中数（钳制事件也计入不命中）。
    @Test
    fun `ig8 invariant event total equals breakdown`() {
        val host = ChalkBandRatioHost()
        host.dispatch(ChalkBandRatioEvent.Push(5))
        host.dispatch(ChalkBandRatioEvent.Push(20))
        host.dispatch(ChalkBandRatioEvent.Push(1))
        host.dispatch(ChalkBandRatioEvent.Push(4))
        val s = host.snapshot()
        assertEquals(
            host.statsSnapshot()["eventTotal"],
            s["inBandCount"]!! + s["outCount"]!!,
        )
    }
}
