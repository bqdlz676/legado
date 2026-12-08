package io.legado.app.core.host.battleloss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 伤亡估算单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class BattlelossHostTest {

    private fun host() = BattlelossHost()

    @Test
    fun `stronger force wins with square law remainder`() {
        val h = host()
        val state = h.estimate(100, 50, 1.0, 1.0, 1000L)
        val ready = state as BattlelossState.Ready
        assertEquals(Verdict.AWon, ready.outcome.verdict)
        assertEquals(86.6025, ready.outcome.aRemaining, 1e-3)
        assertEquals(0.0, ready.outcome.bRemaining, 1e-9)
    }

    @Test
    fun `weaker force loses and is annihilated`() {
        val h = host()
        val state = h.estimate(50, 100, 1.0, 1.0, 1000L)
        val ready = state as BattlelossState.Ready
        assertEquals(Verdict.BWon, ready.outcome.verdict)
        assertEquals(0.0, ready.outcome.aRemaining, 1e-9)
        assertEquals(86.6025, ready.outcome.bRemaining, 1e-3)
    }

    @Test
    fun `equal force and power yields draw`() {
        val h = host()
        val state = h.estimate(100, 100, 1.0, 1.0, 1000L)
        val ready = state as BattlelossState.Ready
        assertEquals(Verdict.Draw, ready.outcome.verdict)
        assertEquals(0.0, ready.outcome.aRemaining, 1e-9)
        assertEquals(0.0, ready.outcome.bRemaining, 1e-9)
    }

    @Test
    fun `power ratio can flip the outcome`() {
        val h = host()
        val state = h.estimate(60, 40, 1.0, 3.0, 1000L)
        val ready = state as BattlelossState.Ready
        assertEquals(Verdict.BWon, ready.outcome.verdict)
        assertEquals(20.0, ready.outcome.bRemaining, 1e-9)
        assertEquals(0.0, ready.outcome.aRemaining, 1e-9)
    }

    @Test
    fun `both sides zero yields empty state`() {
        val h = host()
        val state = h.estimate(0, 0, 1.0, 1.0, 1000L)
        assertTrue(state is BattlelossState.Empty)
        assertEquals(BattlelossStage.Empty, h.stage())
    }

    @Test
    fun `annihilated side leaves other side intact`() {
        val h = host()
        val aDown = h.estimate(0, 30, 1.0, 1.0, 1000L)
        val first = aDown as BattlelossState.Ready
        assertEquals(Verdict.BWon, first.outcome.verdict)
        assertEquals(30.0, first.outcome.bRemaining, 1e-9)
        val bDown = h.estimate(40, 0, 1.0, 1.0, 1000L)
        val second = bDown as BattlelossState.Ready
        assertEquals(Verdict.AWon, second.outcome.verdict)
        assertEquals(40.0, second.outcome.aRemaining, 1e-9)
    }

    @Test
    fun `near tie degrades to draw with clamped remainders`() {
        val h = host()
        val state = h.estimate(1, 1, 1.0, 1.0 + 1e-12, 1000L)
        val degraded = state as BattlelossState.Degraded
        assertEquals(Verdict.Draw, degraded.outcome.verdict)
        assertEquals(0.0, degraded.outcome.aRemaining, 1e-9)
        assertEquals(0.0, degraded.outcome.bRemaining, 1e-9)
        assertEquals(BattlelossStage.Degraded, h.stage())
    }

    @Test
    fun `negative force fails`() {
        val h = host()
        val state = h.estimate(-1, 10, 1.0, 1.0, 1000L)
        val failed = state as BattlelossState.Failed
        assertTrue(failed.reason.contains("negative"))
        assertEquals(BattlelossStage.Failed, h.stage())
    }

    @Test
    fun `non positive power fails`() {
        val h = host()
        val state = h.estimate(10, 10, 0.0, 1.0, 1000L)
        assertTrue(state is BattlelossState.Failed)
    }

    @Test
    fun `non finite power fails`() {
        val h = host()
        val state = h.estimate(10, 10, Double.NaN, 1.0, 1000L)
        assertTrue(state is BattlelossState.Failed)
    }

    @Test
    fun `hit stats accumulate resolved count and probe time`() {
        val h = host()
        h.estimate(100, 50, 1.0, 1.0, 1000L)
        val snap = h.stats().snapshot()
        assertEquals(1, snap.probes)
        assertEquals(1, snap.resolved)
        assertEquals(0, snap.misses)
        assertEquals(1000L, snap.lastProbeMs)
    }

    @Test
    fun `stats merge sums fields and takes later time`() {
        val a = BattlelossStats.Empty.bumpProbe(1000L).bumpHit()
        val b = BattlelossStats.Empty.bumpProbe(2000L).bumpMiss()
        val merged = a.merge(b)
        assertEquals(BattlelossSnapshot(probes = 2, resolved = 1, misses = 1, lastProbeMs = 2000L), merged.snapshot())
    }

    @Test
    fun `illegal and empty inputs count as misses`() {
        val h = host()
        h.estimate(-1, 10, 1.0, 1.0, 1000L)
        h.estimate(0, 0, 1.0, 1.0, 2000L)
        val snap = h.stats().snapshot()
        assertEquals(2, snap.probes)
        assertEquals(0, snap.resolved)
        assertEquals(2, snap.misses)
        assertEquals(2000L, snap.lastProbeMs)
    }

    @Test
    fun `state getter returns current state and ready stage`() {
        val h = host()
        h.estimate(100, 50, 1.0, 1.0, 1000L)
        assertTrue(h.state() is BattlelossState.Ready)
        assertEquals(BattlelossStage.Ready, h.stage())
        assertEquals(h.state(), h.state())
    }
}
