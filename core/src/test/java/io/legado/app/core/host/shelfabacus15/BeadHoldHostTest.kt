package io.legado.app.core.host.shelfabacus15

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * shelfabacus15 算珠门限采样保持状态机纯 JVM 单测。
 *
 * 判据回源 W629 §A：bead [0,24]；sampleMilli = round(10000.0*bead/24.0)；
 * gate = 1500；首采样无条件接受，之后 |sample-held| >= gate 接受，否则保持；
 * scoreMilli = held。断言按快照字段全等比对，改坏即红。
 */
class BeadHoldHostTest {

    // 空态：held 0、两个计数 0、scoreMilli 0，键序与快照声明一致。
    @Test
    fun `ab15 empty state keys and zero`() {
        val host = BeadHoldHost()
        assertEquals(0, host.snapshot()["heldMilli"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        assertEquals(
            listOf("sampleMilli", "heldMilli", "acceptCount", "holdCount", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
        assertEquals(BeadHoldModel(), host.state())
    }

    // 首采样无条件接受：bead 8 → 3333，held 3333，accept 1、hold 0。
    @Test
    fun `ab15 first push accepted unconditionally`() {
        val host = BeadHoldHost()
        host.dispatch(BeadHoldEvent.Push(8))
        assertEquals(3333, host.snapshot()["sampleMilli"])
        assertEquals(3333, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        assertEquals(3333, host.snapshot()["scoreMilli"])
    }

    // 抖动不足门限：9 采样 3750，与 held 3333 差 417 <1500，保持旧值，hold 1。
    @Test
    fun `ab15 jitter below gate holds old held`() {
        val host = BeadHoldHost()
        host.dispatch(BeadHoldEvent.Push(8))
        host.dispatch(BeadHoldEvent.Push(9))
        assertEquals(3750, host.snapshot()["sampleMilli"])
        assertEquals(3333, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(1, host.snapshot()["holdCount"])
    }

    // 基准序列 [8,9,2,14,15,7]：六步 held 迁移与计数逐条命中权威基准。
    @Test
    fun `ab15 baseline sequence six beats`() {
        val host = BeadHoldHost()
        host.dispatch(BeadHoldEvent.Push(8))
        assertEquals(3333, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        host.dispatch(BeadHoldEvent.Push(9))
        assertEquals(3333, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(1, host.snapshot()["holdCount"])
        host.dispatch(BeadHoldEvent.Push(2))
        assertEquals(833, host.snapshot()["heldMilli"])
        assertEquals(2, host.snapshot()["acceptCount"])
        assertEquals(1, host.snapshot()["holdCount"])
        host.dispatch(BeadHoldEvent.Push(14))
        assertEquals(5833, host.snapshot()["heldMilli"])
        assertEquals(3, host.snapshot()["acceptCount"])
        assertEquals(1, host.snapshot()["holdCount"])
        host.dispatch(BeadHoldEvent.Push(15))
        assertEquals(5833, host.snapshot()["heldMilli"])
        assertEquals(3, host.snapshot()["acceptCount"])
        assertEquals(2, host.snapshot()["holdCount"])
        host.dispatch(BeadHoldEvent.Push(7))
        assertEquals(2917, host.snapshot()["heldMilli"])
        assertEquals(4, host.snapshot()["acceptCount"])
        assertEquals(2, host.snapshot()["holdCount"])
    }

    // 基准序列 [3,4]：1250 接受，1667 与 1250 差 417 <1500 保持。
    @Test
    fun `ab15 baseline sequence two beats`() {
        val host = BeadHoldHost()
        host.dispatch(BeadHoldEvent.Push(3))
        assertEquals(1250, host.snapshot()["sampleMilli"])
        assertEquals(1250, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        host.dispatch(BeadHoldEvent.Push(4))
        assertEquals(1667, host.snapshot()["sampleMilli"])
        assertEquals(1250, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(1, host.snapshot()["holdCount"])
    }

    // 向上越门限接受：held 833（bead 2），bead 24 采样 10000，差 9167 >=1500 接受。
    @Test
    fun `ab15 upward crossing gate accepts`() {
        val host = BeadHoldHost()
        host.dispatch(BeadHoldEvent.Push(2))
        host.dispatch(BeadHoldEvent.Push(24))
        assertEquals(10000, host.snapshot()["heldMilli"])
        assertEquals(2, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
    }

    // 向下越门限接受：held 10000（bead 24），bead 2 采样 833，差 9167 >=1500 接受。
    @Test
    fun `ab15 downward crossing gate accepts`() {
        val host = BeadHoldHost()
        host.dispatch(BeadHoldEvent.Push(24))
        host.dispatch(BeadHoldEvent.Push(2))
        assertEquals(833, host.snapshot()["heldMilli"])
        assertEquals(2, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
    }

    // 门限内侧保持：held 0，bead 3 采样 1250，差 1250 <1500，保持 0。
    @Test
    fun `ab15 near boundary below holds`() {
        val host = BeadHoldHost()
        host.dispatch(BeadHoldEvent.Push(0))
        host.dispatch(BeadHoldEvent.Push(3))
        assertEquals(0, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(1, host.snapshot()["holdCount"])
    }

    // 门限外侧接受：held 0，bead 4 采样 1667，差 1667 >=1500，接受。
    @Test
    fun `ab15 near boundary above accepts`() {
        val host = BeadHoldHost()
        host.dispatch(BeadHoldEvent.Push(0))
        host.dispatch(BeadHoldEvent.Push(4))
        assertEquals(1667, host.snapshot()["heldMilli"])
        assertEquals(2, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
    }

    // 上界钳制：100 钳到 24，用钳后值算采样 10000，clampCount 1。
    @Test
    fun `ab15 clamp upper counts and uses clamped sample`() {
        val host = BeadHoldHost()
        host.dispatch(BeadHoldEvent.Push(100))
        assertEquals(24, host.state().bead)
        assertEquals(10000, host.snapshot()["sampleMilli"])
        assertEquals(10000, host.snapshot()["heldMilli"])
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
    }

    // 下界钳制：-5 钳到 0，采样 0，clampCount 1。
    @Test
    fun `ab15 clamp lower counts and uses clamped sample`() {
        val host = BeadHoldHost()
        host.dispatch(BeadHoldEvent.Push(-5))
        assertEquals(0, host.state().bead)
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["heldMilli"])
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
    }

    // 同值重复：第二次采样与 held 差 0 <门限，保持并 hold +1。
    @Test
    fun `ab15 repeated same bead holds`() {
        val host = BeadHoldHost()
        host.dispatch(BeadHoldEvent.Push(8))
        host.dispatch(BeadHoldEvent.Push(8))
        assertEquals(3333, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(1, host.snapshot()["holdCount"])
    }

    // 连续抖动累积 holdCount：held 3333，9/8/9 三步差均 417，全部保持，hold 3。
    @Test
    fun `ab15 continuous hold accumulates hold count`() {
        val host = BeadHoldHost()
        host.dispatch(BeadHoldEvent.Push(8))
        host.dispatch(BeadHoldEvent.Push(9))
        host.dispatch(BeadHoldEvent.Push(8))
        host.dispatch(BeadHoldEvent.Push(9))
        assertEquals(3333, host.snapshot()["heldMilli"])
        assertEquals(1, host.snapshot()["acceptCount"])
        assertEquals(3, host.snapshot()["holdCount"])
    }

    // Reset 复原：多次推送后清空 held 与两个计数，回到空态。
    @Test
    fun `ab15 reset clears held and counts`() {
        val host = BeadHoldHost()
        host.dispatch(BeadHoldEvent.Push(8))
        host.dispatch(BeadHoldEvent.Push(14))
        host.dispatch(BeadHoldEvent.Reset)
        assertEquals(0, host.snapshot()["heldMilli"])
        assertEquals(0, host.snapshot()["sampleMilli"])
        assertEquals(0, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(BeadHoldModel(), host.state())
    }

    // 空态 Reset：无推送，计数仍全零。
    @Test
    fun `ab15 reset on empty`() {
        val host = BeadHoldHost()
        host.dispatch(BeadHoldEvent.Reset)
        assertEquals(0, host.snapshot()["acceptCount"])
        assertEquals(0, host.snapshot()["holdCount"])
        assertEquals(0, host.snapshot()["heldMilli"])
    }

    // 保持路径 scoreMilli 跟随旧 held，不跟随最新 sample。
    @Test
    fun `ab15 score milli equals held after hold`() {
        val host = BeadHoldHost()
        host.dispatch(BeadHoldEvent.Push(8))
        host.dispatch(BeadHoldEvent.Push(9))
        assertEquals(3333, host.snapshot()["scoreMilli"])
        assertFalse(3750 == host.snapshot()["scoreMilli"])
    }

    // 不变式：推送总数 == acceptCount + holdCount。
    @Test
    fun `ab15 invariant pushes equal accept plus hold`() {
        val host = BeadHoldHost()
        host.dispatch(BeadHoldEvent.Push(8))
        host.dispatch(BeadHoldEvent.Push(9))
        host.dispatch(BeadHoldEvent.Push(2))
        host.dispatch(BeadHoldEvent.Push(15))
        val s = host.snapshot()
        assertEquals(4, s["acceptCount"]!! + s["holdCount"]!!)
    }

    // 多步终态：基准序列走完，末位 bead 7、held 与 sample 均为 2917。
    @Test
    fun `ab15 multi event held migration final state`() {
        val host = BeadHoldHost()
        host.dispatch(BeadHoldEvent.Push(8))
        host.dispatch(BeadHoldEvent.Push(9))
        host.dispatch(BeadHoldEvent.Push(2))
        host.dispatch(BeadHoldEvent.Push(14))
        host.dispatch(BeadHoldEvent.Push(15))
        host.dispatch(BeadHoldEvent.Push(7))
        assertEquals(7, host.state().bead)
        assertEquals(2917, host.state().sampleMilli)
        assertEquals(2917, host.state().heldMilli)
        assertEquals(2917, host.snapshot()["scoreMilli"])
    }
}
