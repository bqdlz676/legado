package io.legado.app.core.host.hapticplan

import io.legado.app.core.host.hapticplan.HapticEvent
import io.legado.app.core.host.hapticplan.HapticKind
import io.legado.app.core.host.hapticplan.HapticMark
import io.legado.app.core.host.hapticplan.HapticPlanHost
import io.legado.app.core.host.hapticplan.HapticPlanStats
import io.legado.app.core.host.hapticplan.HapticStage
import io.legado.app.core.host.hapticplan.Pulse
import io.legado.app.core.host.hapticplan.Strength
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 触感计划状态机单测：逐条对照派单 §4 判据，断言均为具体值——改坏行为即变红。
 */
class HapticPlanHostTest {

    private fun request(host: HapticPlanHost, kind: HapticKind, atMs: Long) {
        host.dispatch(HapticEvent.Request(kind, atMs))
    }

    @Test
    fun `long press single medium forty`() {
        val h = HapticPlanHost()
        request(h, HapticKind.LONG_PRESS, 0L)
        val pulses = h.plan.pulses
        assertEquals(1, pulses.size)
        assertEquals(Strength.MEDIUM, pulses[0].strength)
        assertEquals(40, pulses[0].durationMs)
        assertEquals(0L, pulses[0].atMs)
    }

    @Test
    fun `page turn single light thirty`() {
        val h = HapticPlanHost()
        request(h, HapticKind.PAGE_TURN, 0L)
        val p = h.plan.pulses.single()
        assertEquals(Strength.LIGHT, p.strength)
        assertEquals(30, p.durationMs)
    }

    @Test
    fun `select word two light pulses with forty gap`() {
        val h = HapticPlanHost()
        request(h, HapticKind.SELECT_WORD, 0L)
        val pulses = h.plan.pulses
        assertEquals(2, pulses.size)
        assertEquals(Strength.LIGHT, pulses[0].strength)
        assertEquals(20, pulses[0].durationMs)
        assertEquals(0L, pulses[0].atMs)
        assertEquals(Strength.LIGHT, pulses[1].strength)
        assertEquals(20, pulses[1].durationMs)
        assertEquals(60L, pulses[1].atMs)
    }

    @Test
    fun `boundary two medium pulses with sixty gap`() {
        val h = HapticPlanHost()
        request(h, HapticKind.BOUNDARY, 0L)
        val pulses = h.plan.pulses
        assertEquals(2, pulses.size)
        assertEquals(Strength.MEDIUM, pulses[0].strength)
        assertEquals(30, pulses[0].durationMs)
        assertEquals(0L, pulses[0].atMs)
        assertEquals(Strength.MEDIUM, pulses[1].strength)
        assertEquals(30, pulses[1].durationMs)
        assertEquals(90L, pulses[1].atMs)
    }

    @Test
    fun `toggle single light fifteen`() {
        val h = HapticPlanHost()
        request(h, HapticKind.TOGGLE, 0L)
        val p = h.plan.pulses.single()
        assertEquals(Strength.LIGHT, p.strength)
        assertEquals(15, p.durationMs)
    }

    @Test
    fun `total span over two hundred truncates tail`() {
        val h = HapticPlanHost()
        val crafted = listOf(
            Pulse(0L, Strength.MEDIUM, 100),
            Pulse(150L, Strength.MEDIUM, 100),
        )
        h.admit(crafted)
        assertEquals(1, h.plan.pulses.size)
        assertEquals(0L, h.plan.pulses[0].atMs)
        assertEquals(1, h.stats.clippedCount)
        assertEquals(HapticMark.CLIPPED, h.lastMark)
    }

    @Test
    fun `strength decrease after heavy clamps to previous and counts`() {
        val h = HapticPlanHost()
        val crafted = listOf(
            Pulse(0L, Strength.HEAVY, 40),
            Pulse(50L, Strength.LIGHT, 20),
        )
        h.admit(crafted)
        val pulses = h.plan.pulses
        assertEquals(Strength.HEAVY, pulses[0].strength)
        assertEquals(Strength.HEAVY, pulses[1].strength)
        assertEquals(20, pulses[1].durationMs)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(HapticMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `non decreasing medium to heavy stays`() {
        val h = HapticPlanHost()
        val crafted = listOf(
            Pulse(0L, Strength.MEDIUM, 30),
            Pulse(40L, Strength.HEAVY, 30),
        )
        h.admit(crafted)
        assertEquals(Strength.MEDIUM, h.plan.pulses[0].strength)
        assertEquals(Strength.HEAVY, h.plan.pulses[1].strength)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `same kind within eighty millis merges one plan`() {
        val h = HapticPlanHost()
        request(h, HapticKind.LONG_PRESS, 0L)
        request(h, HapticKind.LONG_PRESS, 50L)
        assertEquals(1, h.stats.mergedCount)
        assertEquals(HapticMark.MERGED, h.lastMark)
        // 保留先到：起点仍是 0。
        assertEquals(0L, h.plan.pulses[0].atMs)
    }

    @Test
    fun `same kind beyond eighty millis replaces plan`() {
        val h = HapticPlanHost()
        request(h, HapticKind.LONG_PRESS, 0L)
        request(h, HapticKind.LONG_PRESS, 90L)
        assertEquals(0, h.stats.mergedCount)
        assertEquals(90L, h.plan.pulses[0].atMs)
    }

    @Test
    fun `pulse cap four truncates tail`() {
        val h = HapticPlanHost()
        val crafted = (0 until 5).map { i ->
            Pulse((i * 10).toLong(), Strength.LIGHT, 10)
        }
        h.admit(crafted)
        assertEquals(4, h.plan.pulses.size)
        assertEquals(30L, h.plan.pulses.last().atMs)
        assertEquals(1, h.stats.clippedCount)
    }

    @Test
    fun `unknown kind degrades to empty plan`() {
        val h = HapticPlanHost()
        h.dispatch(HapticEvent.Request(null, 0L))
        assertEquals(1, h.stats.unknownCount)
        assertEquals(HapticStage.Degraded, h.stage)
        assertTrue(h.plan.pulses.isEmpty())
        assertEquals(HapticMark.UNKNOWN, h.lastMark)
    }

    @Test
    fun `stages empty ready failed and reset clears`() {
        val empty = HapticPlanHost()
        assertEquals(HapticStage.Empty, empty.stage)

        val ready = HapticPlanHost()
        request(ready, HapticKind.TOGGLE, 0L)
        assertEquals(HapticStage.Ready, ready.stage)

        val failed = HapticPlanHost()
        failed.dispatch(HapticEvent.DataMissing("触感配置丢失"))
        assertEquals(HapticStage.Failed, failed.stage)
        assertEquals("触感配置丢失", failed.reason)

        ready.dispatch(HapticEvent.Reset)
        assertTrue(ready.plan.pulses.isEmpty())
        assertEquals(HapticStage.Empty, ready.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = HapticPlanHost()
        request(h, HapticKind.TOGGLE, 0L)
        request(h, HapticKind.TOGGLE, 20L)
        h.dispatch(HapticEvent.Request(null, 30L))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["mergedCount"])
        assertEquals(1, snap["unknownCount"])
        val empty = HapticPlanStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    // 边界 · Failed 态后续请求落 INVALID，计划不被改写。
    @Test
    fun `failed stage rejects later request as invalid`() {
        val h = HapticPlanHost()
        h.dispatch(HapticEvent.DataMissing("触感配置丢失"))
        request(h, HapticKind.LONG_PRESS, 5L)
        assertEquals(HapticStage.Failed, h.stage)
        assertEquals(HapticMark.INVALID, h.lastMark)
        assertTrue(h.plan.pulses.isEmpty())
    }

    // 边界 · 合并间隔恰 80ms 不满足 <80，按替换处理。
    @Test
    fun `merge boundary eighty millis does not merge`() {
        val h = HapticPlanHost()
        request(h, HapticKind.LONG_PRESS, 0L)
        request(h, HapticKind.LONG_PRESS, 80L)
        assertEquals(0, h.stats.mergedCount)
        assertEquals(80L, h.plan.pulses[0].atMs)
    }
}
