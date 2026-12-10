package io.legado.app.core.host.inkchromeoxide10

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * inkchromeoxide10 丹铬累加器状态机纯 JVM 单测。
 *
 * 判据回源本单 §B：chrome [0,10]、系数 600（v 0..6000，越界读数按原始值计增量）；
 * acc += v，while acc >= 10000 扣减 10000 且 spillCount +1；scoreMilli = acc。
 * 断言按字段全等比对，改坏即红。
 */
class ChromeAccumulateHostTest {

    // 空态：acc 0、spill 0、scoreMilli 0，键序与快照声明一致。
    @Test
    fun `ic10 empty state zero and keys`() {
        val host = ChromeAccumulateHost()
        assertEquals(0, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("lastValueMilli", "accMilli", "spillCount", "scoreMilli"),
            host.snapshot().keys.toList(),
        )
    }

    // 基准序列一：[3,9,7,10,4]，逐次命中 (v, acc, spill, score)。
    @Test
    fun `ic10 baseline sequence one stepwise`() {
        val host = ChromeAccumulateHost()
        host.dispatch(ChromeAccumulateEvent.Push(3))
        assertEquals(1800, host.snapshot()["lastValueMilli"])
        assertEquals(1800, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
        assertEquals(1800, host.snapshot()["scoreMilli"])

        host.dispatch(ChromeAccumulateEvent.Push(9))
        assertEquals(5400, host.snapshot()["lastValueMilli"])
        assertEquals(7200, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
        assertEquals(7200, host.snapshot()["scoreMilli"])

        host.dispatch(ChromeAccumulateEvent.Push(7))
        assertEquals(4200, host.snapshot()["lastValueMilli"])
        assertEquals(1400, host.snapshot()["accMilli"])
        assertEquals(1, host.snapshot()["spillCount"])
        assertEquals(1400, host.snapshot()["scoreMilli"])

        host.dispatch(ChromeAccumulateEvent.Push(10))
        assertEquals(6000, host.snapshot()["lastValueMilli"])
        assertEquals(7400, host.snapshot()["accMilli"])
        assertEquals(1, host.snapshot()["spillCount"])
        assertEquals(7400, host.snapshot()["scoreMilli"])

        host.dispatch(ChromeAccumulateEvent.Push(4))
        assertEquals(2400, host.snapshot()["lastValueMilli"])
        assertEquals(9800, host.snapshot()["accMilli"])
        assertEquals(1, host.snapshot()["spillCount"])
        assertEquals(9800, host.snapshot()["scoreMilli"])
    }

    // 基准序列二：[2,8]，未溢出。
    @Test
    fun `ic10 baseline sequence two`() {
        val host = ChromeAccumulateHost()
        host.dispatch(ChromeAccumulateEvent.Push(2))
        assertEquals(1200, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
        host.dispatch(ChromeAccumulateEvent.Push(8))
        assertEquals(6000, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
        assertEquals(6000, host.snapshot()["scoreMilli"])
    }

    // 未达阈值不溢出：5*600=3000，acc 3000，spill 0。
    @Test
    fun `ic10 no overflow below threshold`() {
        val host = ChromeAccumulateHost()
        host.dispatch(ChromeAccumulateEvent.Push(5))
        assertEquals(3000, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
    }

    // 越过阈值结转：7*600=4200，再 10*600=6000，10200 扣一轮余 200，spill 1。
    @Test
    fun `ic10 cross threshold spills remainder`() {
        val host = ChromeAccumulateHost()
        host.dispatch(ChromeAccumulateEvent.Push(7))
        host.dispatch(ChromeAccumulateEvent.Push(10))
        assertEquals(200, host.snapshot()["accMilli"])
        assertEquals(1, host.snapshot()["spillCount"])
        assertEquals(200, host.snapshot()["scoreMilli"])
    }

    // 单次 push 连溢两次：34*600=20400，扣两轮后余 400，spill +2。
    @Test
    fun `ic10 single push double spill`() {
        val host = ChromeAccumulateHost()
        host.dispatch(ChromeAccumulateEvent.Push(34))
        assertEquals(400, host.snapshot()["accMilli"])
        assertEquals(2, host.snapshot()["spillCount"])
        assertEquals(400, host.snapshot()["scoreMilli"])
        assertEquals(10, host.state().chrome)
    }

    // 溢出后从剩余额继续累加：7 → 10 溢出余 200，再推 2 叠加 1200 到 1400。
    @Test
    fun `ic10 continue accumulating after overflow`() {
        val host = ChromeAccumulateHost()
        host.dispatch(ChromeAccumulateEvent.Push(7))
        host.dispatch(ChromeAccumulateEvent.Push(10))
        assertEquals(200, host.snapshot()["accMilli"])
        assertEquals(1, host.snapshot()["spillCount"])
        host.dispatch(ChromeAccumulateEvent.Push(2))
        assertEquals(1400, host.snapshot()["accMilli"])
        assertEquals(1, host.snapshot()["spillCount"])
    }

    // reset() 把 acc 与 spillCount 一并清零。
    @Test
    fun `ic10 reset clears acc and spill`() {
        val host = ChromeAccumulateHost()
        host.dispatch(ChromeAccumulateEvent.Push(34))
        host.dispatch(ChromeAccumulateEvent.Reset)
        assertEquals(0, host.state().chrome)
        assertEquals(0, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
        assertEquals(0, host.snapshot()["scoreMilli"])
        assertEquals(0, host.snapshot()["lastValueMilli"])
    }

    // 钳制上界：20 落库到 10，chromeClampCount +1。
    @Test
    fun `ic10 clamp upper bound stores max`() {
        val host = ChromeAccumulateHost()
        host.dispatch(ChromeAccumulateEvent.Push(20))
        assertEquals(10, host.state().chrome)
        assertEquals(1, host.statsSnapshot()["chromeClampCount"])
    }

    // 钳制下界：-3 落库到 0，chromeClampCount +1。
    @Test
    fun `ic10 clamp lower bound stores min`() {
        val host = ChromeAccumulateHost()
        host.dispatch(ChromeAccumulateEvent.Push(-3))
        assertEquals(0, host.state().chrome)
        assertEquals(1, host.statsSnapshot()["chromeClampCount"])
    }

    // 钳制计数累计：一次越上界、一次越下界，clampCount 2。
    @Test
    fun `ic10 clamp count accumulates`() {
        val host = ChromeAccumulateHost()
        host.dispatch(ChromeAccumulateEvent.Push(20))
        host.dispatch(ChromeAccumulateEvent.Push(-3))
        assertEquals(2, host.statsSnapshot()["chromeClampCount"])
    }

    // lastValueMilli 记录本一次增量：3*600=1800。
    @Test
    fun `ic10 last value milli snapshot`() {
        val host = ChromeAccumulateHost()
        host.dispatch(ChromeAccumulateEvent.Push(3))
        assertEquals(1800, host.snapshot()["lastValueMilli"])
    }

    // scoreMilli 与 accMilli 同值：8*600=4800。
    @Test
    fun `ic10 score milli equals acc`() {
        val host = ChromeAccumulateHost()
        host.dispatch(ChromeAccumulateEvent.Push(8))
        assertEquals(host.snapshot()["accMilli"], host.snapshot()["scoreMilli"])
        assertEquals(4800, host.snapshot()["scoreMilli"])
    }

    // eventTotal 逐事件累加：三次 push 计 3。
    @Test
    fun `ic10 event total counts every push`() {
        val host = ChromeAccumulateHost()
        host.dispatch(ChromeAccumulateEvent.Push(3))
        host.dispatch(ChromeAccumulateEvent.Push(9))
        host.dispatch(ChromeAccumulateEvent.Push(4))
        assertEquals(3, host.statsSnapshot()["eventTotal"])
    }

    // 零读数：增量 0，acc 保持 0，状态不变。
    @Test
    fun `ic10 push zero leaves acc unchanged`() {
        val host = ChromeAccumulateHost()
        host.dispatch(ChromeAccumulateEvent.Push(0))
        assertEquals(0, host.snapshot()["accMilli"])
        assertEquals(0, host.snapshot()["spillCount"])
    }

    // 空态 Reset 不产生 success。
    @Test
    fun `ic10 reset on empty no success`() {
        val host = ChromeAccumulateHost()
        host.dispatch(ChromeAccumulateEvent.Reset)
        assertEquals(1, host.statsSnapshot()["eventTotal"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 连续多事件终态：5 → 10 → 2，acc 3000 + 6000 + 1200 = 10200，溢出余 200。
    @Test
    fun `ic10 multi event final snapshot`() {
        val host = ChromeAccumulateHost()
        host.dispatch(ChromeAccumulateEvent.Push(5))
        host.dispatch(ChromeAccumulateEvent.Push(10))
        host.dispatch(ChromeAccumulateEvent.Push(2))
        assertEquals(200, host.snapshot()["accMilli"])
        assertEquals(1, host.snapshot()["spillCount"])
        assertEquals(200, host.snapshot()["scoreMilli"])
    }

    // 溢出后 spill 计数保留：7 → 10 溢出一次，再推 2，spill 仍为 1。
    @Test
    fun `ic10 spill count persists after overflow`() {
        val host = ChromeAccumulateHost()
        host.dispatch(ChromeAccumulateEvent.Push(7))
        host.dispatch(ChromeAccumulateEvent.Push(10))
        assertEquals(1, host.snapshot()["spillCount"])
        host.dispatch(ChromeAccumulateEvent.Push(2))
        assertEquals(1, host.snapshot()["spillCount"])
        assertEquals(1400, host.snapshot()["accMilli"])
    }
}
