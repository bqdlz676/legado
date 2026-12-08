package io.legado.app.core.host.readingchartarium11

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * readingchartarium11 纸页门限采样保持状态机纯 JVM 单测。
 *
 * 判据回源 W629 §C：sheets [0,40]；sampleMilli = sheets*250；gate = 1000；
 * 首采样无条件接受，之后 |sample-held| >= gate 接受，否则保持；scoreMilli = held。
 * 断言按快照字段全等比对，改坏即红。
 */
class SheetHoldHostTest {

    // 空态：held 0、两个计数 0、scoreMilli 0，键序与快照声明一致。
    @Test
    fun `rc11 empty state keys and zero`() {
        val host = SheetHoldHost()
        assertEquals(0, host.snapshot()["heldMilli"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        assertEquals(
            listOf("sampleMilli", "heldMilli", "acceptCount", "holdCount", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
        assertEquals(SheetHoldModel(), host.state())
    }

    // 首采样无条件接受：sheets 20 → 5000，held 5000，accept 1、hold 0。
    @Test
    fun `rc11 first push accepted unconditionally`() {
        val host = SheetHoldHost()
        host.dispatch(SheetHoldEvent.Push(20))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(5000, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 抖动不足门限：10 采样 2500，与 held 2000 差 500 <1000，保持旧值，hold 1。
    @Test
    fun `rc11 jitter below gate holds old held`() {
        val host = SheetHoldHost()
        host.dispatch(SheetHoldEvent.Push(8))
        host.dispatch(SheetHoldEvent.Push(10))
        assertEquals(2500, host.snapshot()["sampleMilli"])
        assertEquals(2000, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(1, host.snapshot()["holdCount"])
    }

    // 基准序列 [20,24,10,36,33]：五步 held 迁移与计数逐条命中权威基准。
    @Test
    fun `rc11 baseline sequence five beats`() {
        val host = SheetHoldHost()
        host.dispatch(SheetHoldEvent.Push(20))
        assertEquals(5000, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        host.dispatch(SheetHoldEvent.Push(24))
        assertEquals(6000, host.snapshot()["heldMilli"])
        assertEquals(2, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        host.dispatch(SheetHoldEvent.Push(10))
        assertEquals(2500, host.snapshot()["heldMilli"])
        assertEquals(3, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        host.dispatch(SheetHoldEvent.Push(36))
        assertEquals(9000, host.snapshot()["heldMilli"])
        assertEquals(4, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        host.dispatch(SheetHoldEvent.Push(33))
        assertEquals(9000, host.snapshot()["heldMilli"])
        assertEquals(4, host.snapshot()["acceptCount"])
        assertEquals(1, host.snapshot()["holdCount"])
    }

    // 基准序列 [8,10]：2000 接受，2500 与 2000 差 500 <1000 保持。
    @Test
    fun `rc11 baseline sequence two beats`() {
        val host = SheetHoldHost()
        host.dispatch(SheetHoldEvent.Push(8))
        assertEquals(2000, host.snapshot()["sampleMilli"])
        assertEquals(2000, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        host.dispatch(SheetHoldEvent.Push(10))
        assertEquals(2500, host.snapshot()["sampleMilli"])
        assertEquals(2000, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(1, host.snapshot()["holdCount"])
    }

    // 正好等于门限算接受：held 0，sheets 4 采样 1000，差 1000 == gate，接受。
    @Test
    fun `rc11 exact equality boundary accepts`() {
        val host = SheetHoldHost()
        host.dispatch(SheetHoldEvent.Push(0))
        host.dispatch(SheetHoldEvent.Push(4))
        assertEquals(1000, host.snapshot()["heldMilli"])
        assertEquals(2, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
    }

    // 向上越门限接受：held 2500（sheets 10），sheets 36 采样 9000，差 6500 >=1000 接受。
    @Test
    fun `rc11 upward crossing gate accepts`() {
        val host = SheetHoldHost()
        host.dispatch(SheetHoldEvent.Push(10))
        host.dispatch(SheetHoldEvent.Push(36))
        assertEquals(9000, host.snapshot()["heldMilli"])
        assertEquals(2, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
    }

    // 向下越门限接受：held 9000（sheets 36），sheets 10 采样 2500，差 6500 >=1000 接受。
    @Test
    fun `rc11 downward crossing gate accepts`() {
        val host = SheetHoldHost()
        host.dispatch(SheetHoldEvent.Push(36))
        host.dispatch(SheetHoldEvent.Push(10))
        assertEquals(2500, host.snapshot()["heldMilli"])
        assertEquals(2, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
    }

    // 门限内侧保持：held 0，sheets 2 采样 500，差 500 <1000，保持 0。
    @Test
    fun `rc11 near boundary below holds`() {
        val host = SheetHoldHost()
        host.dispatch(SheetHoldEvent.Push(0))
        host.dispatch(SheetHoldEvent.Push(2))
        assertEquals(0, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(1, host.snapshot()["holdCount"])
    }

    // 上界钳制：100 钳到 40，用钳后值算采样 10000，clampCount 1。
    @Test
    fun `rc11 clamp upper counts and uses clamped sample`() {
        val host = SheetHoldHost()
        host.dispatch(SheetHoldEvent.Push(100))
        assertEquals(40, host.state().sheets)
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(10000, host.snapshot()["heldMilli"])
        assertEquals(1, host.statsSnapshot()["sheetsClampCount"])
    }

    // 下界钳制：-7 钳到 0，采样 0，clampCount 1。
    @Test
    fun `rc11 clamp lower counts and uses clamped sample`() {
        val host = SheetHoldHost()
        host.dispatch(SheetHoldEvent.Push(-7))
        assertEquals(0, host.state().sheets)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["heldMilli"])
        assertEquals(1, host.statsSnapshot()["sheetsClampCount"])
    }

    // 同值重复：第二次采样与 held 差 0 <门限，保持并 hold +1。
    @Test
    fun `rc11 repeated same sheets holds`() {
        val host = SheetHoldHost()
        host.dispatch(SheetHoldEvent.Push(20))
        host.dispatch(SheetHoldEvent.Push(20))
        assertEquals(5000, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(1, host.snapshot()["holdCount"])
    }

    // 连续抖动累积 holdCount：held 2000，10/8/10 三步差均 500，全部保持，hold 3。
    @Test
    fun `rc11 continuous hold accumulates hold count`() {
        val host = SheetHoldHost()
        host.dispatch(SheetHoldEvent.Push(8))
        host.dispatch(SheetHoldEvent.Push(10))
        host.dispatch(SheetHoldEvent.Push(8))
        host.dispatch(SheetHoldEvent.Push(10))
        assertEquals(2000, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(3, host.snapshot()["holdCount"])
    }

    // Reset 复原：多次推送后清空 held 与两个计数，回到空态。
    @Test
    fun `rc11 reset clears held and counts`() {
        val host = SheetHoldHost()
        host.dispatch(SheetHoldEvent.Push(20))
        host.dispatch(SheetHoldEvent.Push(36))
        host.dispatch(SheetHoldEvent.Reset)
        assertEquals(0, host.snapshot()["heldMilli"])
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(SheetHoldModel(), host.state())
    }

    // 空态 Reset：无推送，计数仍全零。
    @Test
    fun `rc11 reset on empty`() {
        val host = SheetHoldHost()
        host.dispatch(SheetHoldEvent.Reset)
        assertEquals(0, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        assertEquals(0, host.snapshot()["heldMilli"])
    }

    // 保持路径 scoreMilli 跟随旧 held，不跟随最新 sample。
    @Test
    fun `rc11 score milli equals held after hold`() {
        val host = SheetHoldHost()
        host.dispatch(SheetHoldEvent.Push(8))
        host.dispatch(SheetHoldEvent.Push(10))
        assertEquals(2000, host.snapshot()["scoreMilli"])
        assertFalse(2500 == host.snapshot()["scoreMilli"])
    }

    // 不变式：推送总数 == acceptCount + holdCount。
    @Test
    fun `rc11 invariant pushes equal accept plus hold`() {
        val host = SheetHoldHost()
        host.dispatch(SheetHoldEvent.Push(20))
        host.dispatch(SheetHoldEvent.Push(24))
        host.dispatch(SheetHoldEvent.Push(10))
        host.dispatch(SheetHoldEvent.Push(33))
        val s = host.snapshot()
        assertEquals(4, s["acceptCount"]!! + s["holdCount"]!!)
    }

    // 多步终态：基准序列走完，末位 sheets 33、sample 8250、held 9000。
    @Test
    fun `rc11 multi event held migration final state`() {
        val host = SheetHoldHost()
        host.dispatch(SheetHoldEvent.Push(20))
        host.dispatch(SheetHoldEvent.Push(24))
        host.dispatch(SheetHoldEvent.Push(10))
        host.dispatch(SheetHoldEvent.Push(36))
        host.dispatch(SheetHoldEvent.Push(33))
        assertEquals(33, host.state().sheets)
        assertEquals(8250, host.state().sampleMilli)
        assertEquals(9000, host.state().heldMilli)
        assertEquals(9000, host.snapshot()["scoreMilli"])
    }
}
