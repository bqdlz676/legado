package io.legado.app.core.host.inkpalegreen11

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * inkpalegreen11 粉笔门限采样保持状态机纯 JVM 单测。
 *
 * 判据回源 W629 §B：chalk [0,9]；sampleMilli = chalk*1000；gate = 2000；
 * 首采样无条件接受，之后 |sample-held| >= gate 接受，否则保持；scoreMilli = held。
 * 断言按快照字段全等比对，改坏即红。
 */
class ChalkHoldHostTest {

    // 空态：held 0、两个计数 0、scoreMilli 0，键序与快照声明一致。
    @Test
    fun `ip11 empty state keys and zero`() {
        val host = ChalkHoldHost()
        assertEquals(0, host.snapshot()["heldMilli"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        assertEquals(
            listOf("sampleMilli", "heldMilli", "acceptCount", "holdCount", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
        assertEquals(ChalkHoldModel(), host.state())
    }

    // 首采样无条件接受：chalk 5 → 5000，held 5000，accept 1、hold 0。
    @Test
    fun `ip11 first push accepted unconditionally`() {
        val host = ChalkHoldHost()
        host.dispatch(ChalkHoldEvent.Push(5))
        assertEquals(5000, host.snapshot()["sampleMilli"])
        assertEquals(5000, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 抖动不足门限：4 采样 4000，与 held 3000 差 1000 <2000，保持旧值，hold 1。
    @Test
    fun `ip11 jitter below gate holds old held`() {
        val host = ChalkHoldHost()
        host.dispatch(ChalkHoldEvent.Push(3))
        host.dispatch(ChalkHoldEvent.Push(4))
        assertEquals(4000, host.snapshot()["sampleMilli"])
        assertEquals(3000, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(1, host.snapshot()["holdCount"])
    }

    // 基准序列 [5,7,4,9,8]：五步 held 迁移与计数逐条命中权威基准。
    @Test
    fun `ip11 baseline sequence five beats`() {
        val host = ChalkHoldHost()
        host.dispatch(ChalkHoldEvent.Push(5))
        assertEquals(5000, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        host.dispatch(ChalkHoldEvent.Push(7))
        assertEquals(7000, host.snapshot()["heldMilli"])
        assertEquals(2, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        host.dispatch(ChalkHoldEvent.Push(4))
        assertEquals(4000, host.snapshot()["heldMilli"])
        assertEquals(3, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        host.dispatch(ChalkHoldEvent.Push(9))
        assertEquals(9000, host.snapshot()["heldMilli"])
        assertEquals(4, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        host.dispatch(ChalkHoldEvent.Push(8))
        assertEquals(9000, host.snapshot()["heldMilli"])
        assertEquals(4, host.snapshot()["acceptCount"])
        assertEquals(1, host.snapshot()["holdCount"])
    }

    // 基准序列 [3,4]：3000 接受，4000 与 3000 差 1000 <2000 保持。
    @Test
    fun `ip11 baseline sequence two beats`() {
        val host = ChalkHoldHost()
        host.dispatch(ChalkHoldEvent.Push(3))
        assertEquals(3000, host.snapshot()["sampleMilli"])
        assertEquals(3000, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        host.dispatch(ChalkHoldEvent.Push(4))
        assertEquals(4000, host.snapshot()["sampleMilli"])
        assertEquals(3000, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(1, host.snapshot()["holdCount"])
    }

    // 正好等于门限算接受：held 0，chalk 2 采样 2000，差 2000 == gate，接受。
    @Test
    fun `ip11 exact equality boundary accepts`() {
        val host = ChalkHoldHost()
        host.dispatch(ChalkHoldEvent.Push(0))
        host.dispatch(ChalkHoldEvent.Push(2))
        assertEquals(2000, host.snapshot()["heldMilli"])
        assertEquals(2, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
    }

    // 向上越门限接受：held 3000（chalk 3），chalk 9 采样 9000，差 6000 >=2000 接受。
    @Test
    fun `ip11 upward crossing gate accepts`() {
        val host = ChalkHoldHost()
        host.dispatch(ChalkHoldEvent.Push(3))
        host.dispatch(ChalkHoldEvent.Push(9))
        assertEquals(9000, host.snapshot()["heldMilli"])
        assertEquals(2, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
    }

    // 向下越门限接受：held 9000（chalk 9），chalk 3 采样 3000，差 6000 >=2000 接受。
    @Test
    fun `ip11 downward crossing gate accepts`() {
        val host = ChalkHoldHost()
        host.dispatch(ChalkHoldEvent.Push(9))
        host.dispatch(ChalkHoldEvent.Push(3))
        assertEquals(3000, host.snapshot()["heldMilli"])
        assertEquals(2, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
    }

    // 门限内侧保持：held 0，chalk 1 采样 1000，差 1000 <2000，保持 0。
    @Test
    fun `ip11 near boundary below holds`() {
        val host = ChalkHoldHost()
        host.dispatch(ChalkHoldEvent.Push(0))
        host.dispatch(ChalkHoldEvent.Push(1))
        assertEquals(0, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(1, host.snapshot()["holdCount"])
    }

    // 上界钳制：50 钳到 9，用钳后值算采样 9000，clampCount 1。
    @Test
    fun `ip11 clamp upper counts and uses clamped sample`() {
        val host = ChalkHoldHost()
        host.dispatch(ChalkHoldEvent.Push(50))
        assertEquals(9, host.state().chalk)
        assertEquals(9000, host.snapshot()["sampleMilli"])
        assertEquals(9000, host.snapshot()["heldMilli"])
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
    }

    // 下界钳制：-3 钳到 0，采样 0，clampCount 1。
    @Test
    fun `ip11 clamp lower counts and uses clamped sample`() {
        val host = ChalkHoldHost()
        host.dispatch(ChalkHoldEvent.Push(-3))
        assertEquals(0, host.state().chalk)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["heldMilli"])
        assertEquals(1, host.statsSnapshot()["chalkClampCount"])
    }

    // 同值重复：第二次采样与 held 差 0 <门限，保持并 hold +1。
    @Test
    fun `ip11 repeated same chalk holds`() {
        val host = ChalkHoldHost()
        host.dispatch(ChalkHoldEvent.Push(5))
        host.dispatch(ChalkHoldEvent.Push(5))
        assertEquals(5000, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(1, host.snapshot()["holdCount"])
    }

    // 连续抖动累积 holdCount：held 3000，4/3/4 三步差均 1000，全部保持，hold 3。
    @Test
    fun `ip11 continuous hold accumulates hold count`() {
        val host = ChalkHoldHost()
        host.dispatch(ChalkHoldEvent.Push(3))
        host.dispatch(ChalkHoldEvent.Push(4))
        host.dispatch(ChalkHoldEvent.Push(3))
        host.dispatch(ChalkHoldEvent.Push(4))
        assertEquals(3000, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(3, host.snapshot()["holdCount"])
    }

    // Reset 复原：多次推送后清空 held 与两个计数，回到空态。
    @Test
    fun `ip11 reset clears held and counts`() {
        val host = ChalkHoldHost()
        host.dispatch(ChalkHoldEvent.Push(5))
        host.dispatch(ChalkHoldEvent.Push(9))
        host.dispatch(ChalkHoldEvent.Reset)
        assertEquals(0, host.snapshot()["heldMilli"])
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(ChalkHoldModel(), host.state())
    }

    // 空态 Reset：无推送，计数仍全零。
    @Test
    fun `ip11 reset on empty`() {
        val host = ChalkHoldHost()
        host.dispatch(ChalkHoldEvent.Reset)
        assertEquals(0, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        assertEquals(0, host.snapshot()["heldMilli"])
    }

    // 保持路径 scoreMilli 跟随旧 held，不跟随最新 sample。
    @Test
    fun `ip11 score milli equals held after hold`() {
        val host = ChalkHoldHost()
        host.dispatch(ChalkHoldEvent.Push(3))
        host.dispatch(ChalkHoldEvent.Push(4))
        assertEquals(3000, host.snapshot()["scoreMilli"])
        assertFalse(4000 == host.snapshot()["scoreMilli"])
    }

    // 不变式：推送总数 == acceptCount + holdCount。
    @Test
    fun `ip11 invariant pushes equal accept plus hold`() {
        val host = ChalkHoldHost()
        host.dispatch(ChalkHoldEvent.Push(5))
        host.dispatch(ChalkHoldEvent.Push(7))
        host.dispatch(ChalkHoldEvent.Push(4))
        host.dispatch(ChalkHoldEvent.Push(8))
        val s = host.snapshot()
        assertEquals(4, s["acceptCount"]!! + s["holdCount"]!!)
    }

    // 多步终态：基准序列走完，末位 chalk 8、sample 8000、held 9000。
    @Test
    fun `ip11 multi event held migration final state`() {
        val host = ChalkHoldHost()
        host.dispatch(ChalkHoldEvent.Push(5))
        host.dispatch(ChalkHoldEvent.Push(7))
        host.dispatch(ChalkHoldEvent.Push(4))
        host.dispatch(ChalkHoldEvent.Push(9))
        host.dispatch(ChalkHoldEvent.Push(8))
        assertEquals(8, host.state().chalk)
        assertEquals(8000, host.state().sampleMilli)
        assertEquals(9000, host.state().heldMilli)
        assertEquals(9000, host.snapshot()["scoreMilli"])
    }
}
