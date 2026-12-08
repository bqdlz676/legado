package io.legado.app.core.host.readingchartarium8

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * readingchartarium8 笺册闭区间命中率状态机纯 JVM 单测。
 *
 * 判据回源 W624 §C：sheets 域 [0, 40]，命中闭区间 [16, 36]（含两端）；
 * 命中 inBandCount+1、streakIn+1、streakOut=0；不命中 outCount+1、streakOut+1、streakIn=0；
 * ratioMilli = round(10000.0 * inBandCount / 总数)，总数 0 取 0；scoreMilli = ratioMilli。
 * 断言按字段全等比对，改坏即红。
 */
class SheetBandRatioHostTest {

    private fun assertTuple(
        host: SheetBandRatioHost,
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
    fun `rc8 empty state zero and keys`() {
        val host = SheetBandRatioHost()
        assertTuple(host, 0, 0, 0, 0, 0)
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(0, host.statsSnapshot()["sheetsClampCount"])
    }

    // 下界边界命中：16 含在闭区间内，记命中，streakIn=1。
    @Test
    fun `rc8 lower band boundary hit`() {
        val host = SheetBandRatioHost()
        host.dispatch(SheetBandRatioEvent.Push(16))
        assertTuple(host, 1, 0, 10000, 1, 0)
        assertEquals(16, host.state().sheets)
    }

    // 上界边界命中：36 含在闭区间内，记命中，streakIn=1。
    @Test
    fun `rc8 upper band boundary hit`() {
        val host = SheetBandRatioHost()
        host.dispatch(SheetBandRatioEvent.Push(36))
        assertTuple(host, 1, 0, 10000, 1, 0)
        assertEquals(36, host.state().sheets)
    }

    // 区间上方域内值：37 超出 36，记不命中，streakOut=1。
    @Test
    fun `rc8 above band within domain miss`() {
        val host = SheetBandRatioHost()
        host.dispatch(SheetBandRatioEvent.Push(37))
        assertTuple(host, 0, 1, 0, 0, 1)
    }

    // 区间下方域内值：15 低于 16，记不命中，streakOut=1。
    @Test
    fun `rc8 below band within domain miss`() {
        val host = SheetBandRatioHost()
        host.dispatch(SheetBandRatioEvent.Push(15))
        assertTuple(host, 0, 1, 0, 0, 1)
    }

    // 越上界钳制：60 钳到 40，计 sheetsClampCount，钳制值不算命中。
    @Test
    fun `rc8 clamp upper domain`() {
        val host = SheetBandRatioHost()
        host.dispatch(SheetBandRatioEvent.Push(60))
        assertEquals(40, host.state().sheets)
        assertEquals(1, host.statsSnapshot()["sheetsClampCount"])
        assertTuple(host, 0, 1, 0, 0, 1)
    }

    // 越下界钳制：-5 钳到 0，计 sheetsClampCount，按不命中入账。
    @Test
    fun `rc8 clamp lower domain`() {
        val host = SheetBandRatioHost()
        host.dispatch(SheetBandRatioEvent.Push(-5))
        assertEquals(0, host.state().sheets)
        assertEquals(1, host.statsSnapshot()["sheetsClampCount"])
        assertTuple(host, 0, 1, 0, 0, 1)
    }

    // 连续命中：20、30 连中，streakIn 累到 2，streakOut 保持 0。
    @Test
    fun `rc8 consecutive hits streak in`() {
        val host = SheetBandRatioHost()
        host.dispatch(SheetBandRatioEvent.Push(20))
        host.dispatch(SheetBandRatioEvent.Push(30))
        assertTuple(host, 2, 0, 10000, 2, 0)
    }

    // 连续不命中：5、5 连失，streakOut 累到 2，ratio 为 0。
    @Test
    fun `rc8 consecutive misses streak out`() {
        val host = SheetBandRatioHost()
        host.dispatch(SheetBandRatioEvent.Push(5))
        host.dispatch(SheetBandRatioEvent.Push(5))
        assertTuple(host, 0, 2, 0, 0, 2)
    }

    // 连续段交替：20 中 → 12 失 → 30 中，streakIn=1、streakOut=0，命中段重新起算。
    @Test
    fun `rc8 alternating streak resets`() {
        val host = SheetBandRatioHost()
        host.dispatch(SheetBandRatioEvent.Push(20))
        host.dispatch(SheetBandRatioEvent.Push(12))
        host.dispatch(SheetBandRatioEvent.Push(30))
        assertTuple(host, 2, 1, 6667, 1, 0)
    }

    // 全不命中：5、12、38 全部落区间外，ratioMilli 为 0。
    @Test
    fun `rc8 all miss ratio zero`() {
        val host = SheetBandRatioHost()
        host.dispatch(SheetBandRatioEvent.Push(5))
        host.dispatch(SheetBandRatioEvent.Push(12))
        host.dispatch(SheetBandRatioEvent.Push(38))
        assertTuple(host, 0, 3, 0, 0, 3)
    }

    // 基准主序列 [20,30,45,12,38]：逐步比对计数、千分比与连续段演化；45 钳到 40。
    @Test
    fun `rc8 baseline main sequence`() {
        val host = SheetBandRatioHost()
        host.dispatch(SheetBandRatioEvent.Push(20))
        assertTuple(host, 1, 0, 10000, 1, 0)
        host.dispatch(SheetBandRatioEvent.Push(30))
        assertTuple(host, 2, 0, 10000, 2, 0)
        host.dispatch(SheetBandRatioEvent.Push(45))
        assertEquals(40, host.state().sheets)
        assertEquals(1, host.statsSnapshot()["sheetsClampCount"])
        assertTuple(host, 2, 1, 6667, 0, 1)
        host.dispatch(SheetBandRatioEvent.Push(12))
        assertTuple(host, 2, 2, 5000, 0, 2)
        host.dispatch(SheetBandRatioEvent.Push(38))
        assertTuple(host, 2, 3, 4000, 0, 3)
    }

    // 基准尾序列 [5,5]：空态起算，两步全失，ratio 始终 0。
    @Test
    fun `rc8 baseline tail sequence`() {
        val host = SheetBandRatioHost()
        host.dispatch(SheetBandRatioEvent.Push(5))
        assertTuple(host, 0, 1, 0, 0, 1)
        host.dispatch(SheetBandRatioEvent.Push(5))
        assertTuple(host, 0, 2, 0, 0, 2)
    }

    // scoreMilli 与 ratioMilli 同值：混合序列后两者逐字段相等。
    @Test
    fun `rc8 score milli equals ratio milli`() {
        val host = SheetBandRatioHost()
        host.dispatch(SheetBandRatioEvent.Push(20))
        host.dispatch(SheetBandRatioEvent.Push(12))
        host.dispatch(SheetBandRatioEvent.Push(30))
        assertEquals(host.snapshot()["ratioMilli"], host.snapshot()["scoreMilli"])
        assertEquals(6667, host.snapshot()["scoreMilli"])
    }

    // 快照键序：命中数、不命中数、ratio、命中连续段、不命中连续段、score。
    @Test
    fun `rc8 snapshot keys order`() {
        val host = SheetBandRatioHost()
        assertEquals(
            listOf("inBandCount", "outCount", "ratioMilli", "streakIn", "streakOut", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 钳制计数累加：先越上界再越下界，sheetsClampCount 累到 2。
    @Test
    fun `rc8 clamp count accumulates`() {
        val host = SheetBandRatioHost()
        host.dispatch(SheetBandRatioEvent.Push(60))
        host.dispatch(SheetBandRatioEvent.Push(-1))
        assertEquals(2, host.statsSnapshot()["sheetsClampCount"])
        assertEquals(2, host.statsSnapshot()["eventTotal"])
    }

    // reset 全清：混合投递后 Reset，两个计数与两个连续段全部归零，读数回零。
    @Test
    fun `rc8 reset clears all`() {
        val host = SheetBandRatioHost()
        host.dispatch(SheetBandRatioEvent.Push(20))
        host.dispatch(SheetBandRatioEvent.Push(12))
        host.dispatch(SheetBandRatioEvent.Push(38))
        host.dispatch(SheetBandRatioEvent.Reset)
        assertTuple(host, 0, 0, 0, 0, 0)
        assertEquals(0, host.state().sheets)
    }

    // 不变式：eventTotal 恒等于命中数加不命中数（钳制事件也计入不命中）。
    @Test
    fun `rc8 invariant event total equals breakdown`() {
        val host = SheetBandRatioHost()
        host.dispatch(SheetBandRatioEvent.Push(20))
        host.dispatch(SheetBandRatioEvent.Push(60))
        host.dispatch(SheetBandRatioEvent.Push(12))
        host.dispatch(SheetBandRatioEvent.Push(30))
        val s = host.snapshot()
        assertEquals(
            host.statsSnapshot()["eventTotal"],
            s["inBandCount"]!! + s["outCount"]!!,
        )
    }
}
