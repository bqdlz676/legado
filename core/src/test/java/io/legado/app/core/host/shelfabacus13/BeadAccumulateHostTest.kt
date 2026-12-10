package io.legado.app.core.host.shelfabacus13

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * shelfabacus13 算珠累加器状态机纯 JVM 单测。
 *
 * 判据回源本单 §A：bead [0,24]、系数 250（v 0..6000，越界读数按原始值计增量）；
 * acc += v，while acc >= 10000 扣减 10000 且 spillCount +1；scoreMilli = acc。
 * 断言按字段全等比对，改坏即红。
 */
class BeadAccumulateHostTest {

    // 空态：acc 0、spill 0、scoreMilli 0，键序与快照声明一致。
    @Test
    fun `ab13 empty state zero and keys`() {
        val host = BeadAccumulateHost()
        assertEquals(0, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("lastValueMilli", "accMilli", "spillCount", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 基准序列一：[5,20,15,40,3]，逐次命中 (v, acc, spill, score)。
    @Test
    fun `ab13 baseline sequence one stepwise`() {
        val host = BeadAccumulateHost()
        host.dispatch(BeadAccumulateEvent.Push(5))
        assertEquals(1250, host.snapshot()["lastValueMilli"])
        assertEquals(1250, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
        assertEquals(1250, host.snapshot()["scoreMilli"])

        host.dispatch(BeadAccumulateEvent.Push(20))
        assertEquals(5000, host.snapshot()["lastValueMilli"])
        assertEquals(6250, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
        assertEquals(6250, host.snapshot()["scoreMilli"])

        host.dispatch(BeadAccumulateEvent.Push(15))
        assertEquals(3750, host.snapshot()["lastValueMilli"])
        assertEquals(0, host.snapshot()["accMilli"])
        assertEquals(1, host.snapshot()["spillCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])

        host.dispatch(BeadAccumulateEvent.Push(40))
        assertEquals(10000, host.snapshot()["lastValueMilli"])
        assertEquals(0, host.snapshot()["accMilli"])
        assertEquals(2, host.snapshot()["spillCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(24, host.state().bead)

        host.dispatch(BeadAccumulateEvent.Push(3))
        assertEquals(750, host.snapshot()["lastValueMilli"])
        assertEquals(750, host.snapshot()["accMilli"])
        assertEquals(2, host.snapshot()["spillCount"])
        assertEquals(750, host.snapshot()["scoreMilli"])
    }

    // 基准序列二：[10,10]，未溢出。
    @Test
    fun `ab13 baseline sequence two`() {
        val host = BeadAccumulateHost()
        host.dispatch(BeadAccumulateEvent.Push(10))
        assertEquals(2500, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
        host.dispatch(BeadAccumulateEvent.Push(10))
        assertEquals(5000, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // 未达阈值不溢出：9*250=2250，acc 2250，spill 0。
    @Test
    fun `ab13 no overflow below threshold`() {
        val host = BeadAccumulateHost()
        host.dispatch(BeadAccumulateEvent.Push(9))
        assertEquals(2250, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
    }

    // 恰好等于 10000：两次 20 各 5000，累计 10000 溢出一次，acc 归 0。
    @Test
    fun `ab13 overflow exactly ten thousand zeroes acc`() {
        val host = BeadAccumulateHost()
        host.dispatch(BeadAccumulateEvent.Push(20))
        host.dispatch(BeadAccumulateEvent.Push(20))
        assertEquals(0, host.snapshot()["accMilli"])
        assertEquals(1, host.snapshot()["spillCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 单次 push 连溢两次：80*250=20000，扣两轮后 acc 0，spill +2。
    @Test
    fun `ab13 single push double spill`() {
        val host = BeadAccumulateHost()
        host.dispatch(BeadAccumulateEvent.Push(80))
        assertEquals(0, host.snapshot()["accMilli"])
        assertEquals(2, host.snapshot()["spillCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
    }

    // 溢出后从剩余额继续累加：15 → 40 → 5，第二次溢出后 acc 3750，再叠加 1250 到 5000。
    @Test
    fun `ab13 continue accumulating after overflow`() {
        val host = BeadAccumulateHost()
        host.dispatch(BeadAccumulateEvent.Push(15))
        host.dispatch(BeadAccumulateEvent.Push(40))
        assertEquals(3750, host.snapshot()["accMilli"])
        assertEquals(1, host.snapshot()["spillCount"])
        host.dispatch(BeadAccumulateEvent.Push(5))
        assertEquals(5000, host.snapshot()["accMilli"])
        assertEquals(1, host.snapshot()["spillCount"])
    }

    // reset() 把 acc 与 spillCount 一并清零。
    @Test
    fun `ab13 reset clears acc and spill`() {
        val host = BeadAccumulateHost()
        host.dispatch(BeadAccumulateEvent.Push(40))
        host.dispatch(BeadAccumulateEvent.Reset)
        assertEquals(0, host.state().bead)
        assertEquals(0, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["lastValueMilli"])
    }

    // 钳制上界：40 落库到 24，beadClampCount +1。
    @Test
    fun `ab13 clamp upper bound stores max`() {
        val host = BeadAccumulateHost()
        host.dispatch(BeadAccumulateEvent.Push(40))
        assertEquals(24, host.state().bead)
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
    }

    // 钳制下界：-5 落库到 0，beadClampCount +1。
    @Test
    fun `ab13 clamp lower bound stores min`() {
        val host = BeadAccumulateHost()
        host.dispatch(BeadAccumulateEvent.Push(-5))
        assertEquals(0, host.state().bead)
        assertEquals(1, host.statsSnapshot()["beadClampCount"])
    }

    // 钳制计数累计：一次越上界、一次越下界，clampCount 2。
    @Test
    fun `ab13 clamp count accumulates`() {
        val host = BeadAccumulateHost()
        host.dispatch(BeadAccumulateEvent.Push(40))
        host.dispatch(BeadAccumulateEvent.Push(-5))
        assertEquals(2, host.statsSnapshot()["beadClampCount"])
    }

    // lastValueMilli 记录本一次增量：5*250=1250。
    @Test
    fun `ab13 last value milli snapshot`() {
        val host = BeadAccumulateHost()
        host.dispatch(BeadAccumulateEvent.Push(5))
        assertEquals(1250, host.snapshot()["lastValueMilli"])
    }

    // scoreMilli 与 accMilli 同值：20*250=5000。
    @Test
    fun `ab13 score milli equals acc`() {
        val host = BeadAccumulateHost()
        host.dispatch(BeadAccumulateEvent.Push(20))
        assertEquals(host.snapshot()["accMilli"], host.snapshot()["scoreMilli"])
        assertEquals(5000, host.snapshot()["scoreMilli"])
    }

    // eventTotal 逐事件累加：三次 push 计 3。
    @Test
    fun `ab13 event total counts every push`() {
        val host = BeadAccumulateHost()
        host.dispatch(BeadAccumulateEvent.Push(5))
        host.dispatch(BeadAccumulateEvent.Push(20))
        host.dispatch(BeadAccumulateEvent.Push(3))
        assertEquals(3, host.statsSnapshot()["eventTotal"])
    }

    // 零读数：增量 0，acc 保持 0，状态不变。
    @Test
    fun `ab13 push zero leaves acc unchanged`() {
        val host = BeadAccumulateHost()
        host.dispatch(BeadAccumulateEvent.Push(0))
        assertEquals(0, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
    }

    // 空态 Reset 不产生 success。
    @Test
    fun `ab13 reset on empty no success`() {
        val host = BeadAccumulateHost()
        host.dispatch(BeadAccumulateEvent.Reset)
        assertEquals(1, host.statsSnapshot()["eventTotal"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 连续多事件终态：8 → 24 → 3，acc 2000 + 6000 + 750 = 8750，未溢出。
    @Test
    fun `ab13 multi event final snapshot`() {
        val host = BeadAccumulateHost()
        host.dispatch(BeadAccumulateEvent.Push(8))
        host.dispatch(BeadAccumulateEvent.Push(24))
        host.dispatch(BeadAccumulateEvent.Push(3))
        assertEquals(8750, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
        assertEquals(8750, host.snapshot()["scoreMilli"])
    }

    // 溢出后 spill 计数保留：15 → 40 溢出一次，再推 3，spill 仍为 1。
    @Test
    fun `ab13 spill count persists after overflow`() {
        val host = BeadAccumulateHost()
        host.dispatch(BeadAccumulateEvent.Push(15))
        host.dispatch(BeadAccumulateEvent.Push(40))
        assertEquals(1, host.snapshot()["spillCount"])
        host.dispatch(BeadAccumulateEvent.Push(3))
        assertEquals(1, host.snapshot()["spillCount"])
        // 依同件多数用例口径：结转 acc 3750 + 3×250=750 = 4500，未再溢出。
        assertEquals(4500, host.snapshot()["accMilli"])
    }

}
