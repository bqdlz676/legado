package io.legado.app.core.host.shelfmeniscus8

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * shelfmeniscus8 跨距闭区间命中率状态机纯 JVM 单测。
 *
 * 判据回源 W624 §A：span 域 [0, 20]，命中闭区间 [6, 14]（含两端）；
 * 命中 inBandCount+1、streakIn+1、streakOut=0；不命中 outCount+1、streakOut+1、streakIn=0；
 * ratioMilli = round(10000.0 * inBandCount / 总数)，总数 0 取 0；scoreMilli = ratioMilli。
 * 断言按字段全等比对，改坏即红。
 */
class SpanBandRatioHostTest {

    private fun assertTuple(
        host: SpanBandRatioHost,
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
    fun `sm8 empty state zero and keys`() {
        val host = SpanBandRatioHost()
        assertTuple(host, 0, 0, 0, 0, 0)
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(0, host.statsSnapshot()["spanClampCount"])
    }

    // 下界边界命中：6 含在闭区间内，记命中，streakIn=1。
    @Test
    fun `sm8 lower band boundary hit`() {
        val host = SpanBandRatioHost()
        host.dispatch(SpanBandRatioEvent.Push(6))
        assertTuple(host, 1, 0, 10000, 1, 0)
        assertEquals(6, host.state().span)
    }

    // 上界边界命中：14 含在闭区间内，记命中，streakIn=1。
    @Test
    fun `sm8 upper band boundary hit`() {
        val host = SpanBandRatioHost()
        host.dispatch(SpanBandRatioEvent.Push(14))
        assertTuple(host, 1, 0, 10000, 1, 0)
        assertEquals(14, host.state().span)
    }

    // 区间上方域内值：15 超出 14，记不命中，streakOut=1。
    @Test
    fun `sm8 above band within domain miss`() {
        val host = SpanBandRatioHost()
        host.dispatch(SpanBandRatioEvent.Push(15))
        assertTuple(host, 0, 1, 0, 0, 1)
    }

    // 区间下方域内值：5 低于 6，记不命中，streakOut=1。
    @Test
    fun `sm8 below band within domain miss`() {
        val host = SpanBandRatioHost()
        host.dispatch(SpanBandRatioEvent.Push(5))
        assertTuple(host, 0, 1, 0, 0, 1)
    }

    // 越上界钳制：200 钳到 20，计 spanClampCount，钳制值不算命中。
    @Test
    fun `sm8 clamp upper domain`() {
        val host = SpanBandRatioHost()
        host.dispatch(SpanBandRatioEvent.Push(200))
        assertEquals(20, host.state().span)
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
        assertTuple(host, 0, 1, 0, 0, 1)
    }

    // 越下界钳制：-7 钳到 0，计 spanClampCount，按不命中入账。
    @Test
    fun `sm8 clamp lower domain`() {
        val host = SpanBandRatioHost()
        host.dispatch(SpanBandRatioEvent.Push(-7))
        assertEquals(0, host.state().span)
        assertEquals(1, host.statsSnapshot()["spanClampCount"])
        assertTuple(host, 0, 1, 0, 0, 1)
    }

    // 连续命中：8、12 连中，streakIn 累到 2，streakOut 保持 0。
    @Test
    fun `sm8 consecutive hits streak in`() {
        val host = SpanBandRatioHost()
        host.dispatch(SpanBandRatioEvent.Push(8))
        host.dispatch(SpanBandRatioEvent.Push(12))
        assertTuple(host, 2, 0, 10000, 2, 0)
    }

    // 连续不命中：2、3 连失，streakOut 累到 2，ratio 为 0。
    @Test
    fun `sm8 consecutive misses streak out`() {
        val host = SpanBandRatioHost()
        host.dispatch(SpanBandRatioEvent.Push(2))
        host.dispatch(SpanBandRatioEvent.Push(3))
        assertTuple(host, 0, 2, 0, 0, 2)
    }

    // 连续段交替：8 中 → 2 失 → 10 中，streakIn=1、streakOut=0，命中段重新起算。
    @Test
    fun `sm8 alternating streak resets`() {
        val host = SpanBandRatioHost()
        host.dispatch(SpanBandRatioEvent.Push(8))
        host.dispatch(SpanBandRatioEvent.Push(2))
        host.dispatch(SpanBandRatioEvent.Push(10))
        assertTuple(host, 2, 1, 6667, 1, 0)
    }

    // 全不命中：1、2、3 全部落区间外，ratioMilli 为 0。
    @Test
    fun `sm8 all miss ratio zero`() {
        val host = SpanBandRatioHost()
        host.dispatch(SpanBandRatioEvent.Push(1))
        host.dispatch(SpanBandRatioEvent.Push(2))
        host.dispatch(SpanBandRatioEvent.Push(3))
        assertTuple(host, 0, 3, 0, 0, 3)
    }

    // 基准主序列 [8,12,3,10,20,9]：逐步比对计数、千分比与连续段演化。
    @Test
    fun `sm8 baseline main sequence`() {
        val host = SpanBandRatioHost()
        host.dispatch(SpanBandRatioEvent.Push(8))
        assertTuple(host, 1, 0, 10000, 1, 0)
        host.dispatch(SpanBandRatioEvent.Push(12))
        assertTuple(host, 2, 0, 10000, 2, 0)
        host.dispatch(SpanBandRatioEvent.Push(3))
        assertTuple(host, 2, 1, 6667, 0, 1)
        host.dispatch(SpanBandRatioEvent.Push(10))
        assertTuple(host, 3, 1, 7500, 1, 0)
        host.dispatch(SpanBandRatioEvent.Push(20))
        assertTuple(host, 3, 2, 6000, 0, 1)
        host.dispatch(SpanBandRatioEvent.Push(9))
        assertTuple(host, 4, 2, 6667, 1, 0)
    }

    // 基准尾序列 [2,3]：空态起算，两步全失，ratio 始终 0。
    @Test
    fun `sm8 baseline tail sequence`() {
        val host = SpanBandRatioHost()
        host.dispatch(SpanBandRatioEvent.Push(2))
        assertTuple(host, 0, 1, 0, 0, 1)
        host.dispatch(SpanBandRatioEvent.Push(3))
        assertTuple(host, 0, 2, 0, 0, 2)
    }

    // scoreMilli 与 ratioMilli 同值：混合序列后两者逐字段相等。
    @Test
    fun `sm8 score milli equals ratio milli`() {
        val host = SpanBandRatioHost()
        host.dispatch(SpanBandRatioEvent.Push(8))
        host.dispatch(SpanBandRatioEvent.Push(3))
        host.dispatch(SpanBandRatioEvent.Push(10))
        assertEquals(host.snapshot()["ratioMilli"], host.snapshot()["scoreMilli"])
        assertEquals(6667, host.snapshot()["scoreMilli"])
    }

    // 快照键序：命中数、不命中数、ratio、命中连续段、不命中连续段、score。
    @Test
    fun `sm8 snapshot keys order`() {
        val host = SpanBandRatioHost()
        assertEquals(
            listOf("inBandCount", "outCount", "ratioMilli", "streakIn", "streakOut", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 钳制计数累加：先越上界再越下界，spanClampCount 累到 2。
    @Test
    fun `sm8 clamp count accumulates`() {
        val host = SpanBandRatioHost()
        host.dispatch(SpanBandRatioEvent.Push(200))
        host.dispatch(SpanBandRatioEvent.Push(-1))
        assertEquals(2, host.statsSnapshot()["spanClampCount"])
        assertEquals(2, host.statsSnapshot()["eventTotal"])
    }

    // reset 全清：混合投递后 Reset，两个计数与两个连续段全部归零，读数回零。
    @Test
    fun `sm8 reset clears all`() {
        val host = SpanBandRatioHost()
        host.dispatch(SpanBandRatioEvent.Push(8))
        host.dispatch(SpanBandRatioEvent.Push(2))
        host.dispatch(SpanBandRatioEvent.Push(3))
        host.dispatch(SpanBandRatioEvent.Reset)
        assertTuple(host, 0, 0, 0, 0, 0)
        assertEquals(0, host.state().span)
    }

    // 不变式：eventTotal 恒等于命中数加不命中数（钳制事件也计入不命中）。
    @Test
    fun `sm8 invariant event total equals breakdown`() {
        val host = SpanBandRatioHost()
        host.dispatch(SpanBandRatioEvent.Push(8))
        host.dispatch(SpanBandRatioEvent.Push(200))
        host.dispatch(SpanBandRatioEvent.Push(3))
        host.dispatch(SpanBandRatioEvent.Push(10))
        val s = host.snapshot()
        assertEquals(
            host.statsSnapshot()["eventTotal"],
            s["inBandCount"]!! + s["outCount"]!!,
        )
    }
}
