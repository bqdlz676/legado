package io.legado.app.core.host.readingpinax10

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * readingpinax10 笺签累加器状态机纯 JVM 单测。
 *
 * 判据回源本单 §C：slips [0,36]、系数 150（v 0..5400，越界读数按原始值计增量）；
 * acc += v，while acc >= 10000 扣减 10000 且 spillCount +1；scoreMilli = acc。
 * 断言按字段全等比对，改坏即红。
 */
class SlipAccumulateHostTest {

    // 空态：acc 0、spill 0、scoreMilli 0，键序与快照声明一致。
    @Test
    fun `rp10 empty state zero and keys`() {
        val host = SlipAccumulateHost()
        assertEquals(0, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("lastValueMilli", "accMilli", "spillCount", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 基准序列一：[9,25,18,36,4]，逐次命中 (v, acc, spill, score)。
    @Test
    fun `rp10 baseline sequence one stepwise`() {
        val host = SlipAccumulateHost()
        host.dispatch(SlipAccumulateEvent.Push(9))
        assertEquals(1350, host.snapshot()["lastValueMilli"])
        assertEquals(1350, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
        assertEquals(1350, host.snapshot()["scoreMilli"])

        host.dispatch(SlipAccumulateEvent.Push(25))
        assertEquals(3750, host.snapshot()["lastValueMilli"])
        assertEquals(5100, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
        assertEquals(5100, host.snapshot()["scoreMilli"])

        host.dispatch(SlipAccumulateEvent.Push(18))
        assertEquals(2700, host.snapshot()["lastValueMilli"])
        assertEquals(7800, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
        assertEquals(7800, host.snapshot()["scoreMilli"])

        host.dispatch(SlipAccumulateEvent.Push(36))
        assertEquals(5400, host.snapshot()["lastValueMilli"])
        assertEquals(3200, host.snapshot()["accMilli"])
        assertEquals(1, host.snapshot()["spillCount"])
        assertEquals(3200, host.snapshot()["scoreMilli"])

        host.dispatch(SlipAccumulateEvent.Push(4))
        assertEquals(600, host.snapshot()["lastValueMilli"])
        assertEquals(3800, host.snapshot()["accMilli"])
        assertEquals(1, host.snapshot()["spillCount"])
        assertEquals(3800, host.snapshot()["scoreMilli"])
    }

    // 基准序列二：[10,30]，未溢出。
    @Test
    fun `rp10 baseline sequence two`() {
        val host = SlipAccumulateHost()
        host.dispatch(SlipAccumulateEvent.Push(10))
        assertEquals(1500, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
        host.dispatch(SlipAccumulateEvent.Push(30))
        assertEquals(6000, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
        assertEquals(6000, host.snapshot()["scoreMilli"])
    }

    // 未达阈值不溢出：12*150=1800，acc 1800，spill 0。
    @Test
    fun `rp10 no overflow below threshold`() {
        val host = SlipAccumulateHost()
        host.dispatch(SlipAccumulateEvent.Push(12))
        assertEquals(1800, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
    }

    // 越过阈值结转：两次 36 各 5400，合计 10800 扣一轮余 800，spill 1。
    @Test
    fun `rp10 cross threshold spills remainder`() {
        val host = SlipAccumulateHost()
        host.dispatch(SlipAccumulateEvent.Push(36))
        host.dispatch(SlipAccumulateEvent.Push(36))
        assertEquals(800, host.snapshot()["accMilli"])
        assertEquals(1, host.snapshot()["spillCount"])
        assertEquals(800, host.snapshot()["scoreMilli"])
    }

    // 单次 push 连溢两次：140*150=21000，扣两轮后余 1000，spill +2。
    @Test
    fun `rp10 single push double spill`() {
        val host = SlipAccumulateHost()
        host.dispatch(SlipAccumulateEvent.Push(140))
        assertEquals(1000, host.snapshot()["accMilli"])
        assertEquals(2, host.snapshot()["spillCount"])
        assertEquals(1000, host.snapshot()["scoreMilli"])
        assertEquals(36, host.state().slips)
    }

    // 溢出后从剩余额继续累加：两次 36 溢出余 800，再推 4 叠加 600 到 1400。
    @Test
    fun `rp10 continue accumulating after overflow`() {
        val host = SlipAccumulateHost()
        host.dispatch(SlipAccumulateEvent.Push(36))
        host.dispatch(SlipAccumulateEvent.Push(36))
        assertEquals(800, host.snapshot()["accMilli"])
        assertEquals(1, host.snapshot()["spillCount"])
        host.dispatch(SlipAccumulateEvent.Push(4))
        assertEquals(1400, host.snapshot()["accMilli"])
        assertEquals(1, host.snapshot()["spillCount"])
    }

    // reset() 把 acc 与 spillCount 一并清零。
    @Test
    fun `rp10 reset clears acc and spill`() {
        val host = SlipAccumulateHost()
        host.dispatch(SlipAccumulateEvent.Push(140))
        host.dispatch(SlipAccumulateEvent.Reset)
        assertEquals(0, host.state().slips)
        assertEquals(0, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["lastValueMilli"])
    }

    // 钳制上界：50 落库到 36，slipsClampCount +1。
    @Test
    fun `rp10 clamp upper bound stores max`() {
        val host = SlipAccumulateHost()
        host.dispatch(SlipAccumulateEvent.Push(50))
        assertEquals(36, host.state().slips)
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
    }

    // 钳制下界：-9 落库到 0，slipsClampCount +1。
    @Test
    fun `rp10 clamp lower bound stores min`() {
        val host = SlipAccumulateHost()
        host.dispatch(SlipAccumulateEvent.Push(-9))
        assertEquals(0, host.state().slips)
        assertEquals(1, host.statsSnapshot()["slipsClampCount"])
    }

    // 钳制计数累计：一次越上界、一次越下界，clampCount 2。
    @Test
    fun `rp10 clamp count accumulates`() {
        val host = SlipAccumulateHost()
        host.dispatch(SlipAccumulateEvent.Push(50))
        host.dispatch(SlipAccumulateEvent.Push(-9))
        assertEquals(2, host.statsSnapshot()["slipsClampCount"])
    }

    // lastValueMilli 记录本一次增量：9*150=1350。
    @Test
    fun `rp10 last value milli snapshot`() {
        val host = SlipAccumulateHost()
        host.dispatch(SlipAccumulateEvent.Push(9))
        assertEquals(1350, host.snapshot()["lastValueMilli"])
    }

    // scoreMilli 与 accMilli 同值：30*150=4500。
    @Test
    fun `rp10 score milli equals acc`() {
        val host = SlipAccumulateHost()
        host.dispatch(SlipAccumulateEvent.Push(30))
        assertEquals(host.snapshot()["accMilli"], host.snapshot()["scoreMilli"])
        assertEquals(4500, host.snapshot()["scoreMilli"])
    }

    // eventTotal 逐事件累加：三次 push 计 3。
    @Test
    fun `rp10 event total counts every push`() {
        val host = SlipAccumulateHost()
        host.dispatch(SlipAccumulateEvent.Push(9))
        host.dispatch(SlipAccumulateEvent.Push(25))
        host.dispatch(SlipAccumulateEvent.Push(4))
        assertEquals(3, host.statsSnapshot()["eventTotal"])
    }

    // 零读数：增量 0，acc 保持 0，状态不变。
    @Test
    fun `rp10 push zero leaves acc unchanged`() {
        val host = SlipAccumulateHost()
        host.dispatch(SlipAccumulateEvent.Push(0))
        assertEquals(0, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
    }

    // 空态 Reset 不产生 success。
    @Test
    fun `rp10 reset on empty no success`() {
        val host = SlipAccumulateHost()
        host.dispatch(SlipAccumulateEvent.Reset)
        assertEquals(1, host.statsSnapshot()["eventTotal"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 连续多事件终态：12 → 36 → 6，acc 1800 + 5400 + 900 = 8100，未溢出。
    @Test
    fun `rp10 multi event final snapshot`() {
        val host = SlipAccumulateHost()
        host.dispatch(SlipAccumulateEvent.Push(12))
        host.dispatch(SlipAccumulateEvent.Push(36))
        host.dispatch(SlipAccumulateEvent.Push(6))
        assertEquals(8100, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
        assertEquals(8100, host.snapshot()["scoreMilli"])
    }

    // 溢出后 spill 计数保留：两次 36 溢出一次，再推 4，spill 仍为 1。
    @Test
    fun `rp10 spill count persists after overflow`() {
        val host = SlipAccumulateHost()
        host.dispatch(SlipAccumulateEvent.Push(36))
        host.dispatch(SlipAccumulateEvent.Push(36))
        assertEquals(1, host.snapshot()["spillCount"])
        host.dispatch(SlipAccumulateEvent.Push(4))
        assertEquals(1, host.snapshot()["spillCount"])
        assertEquals(1400, host.snapshot()["accMilli"])
    }
}
