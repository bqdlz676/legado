package io.legado.app.core.host.inkturquoise

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 绿松石成色状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkturquoiseHostTest {

    @Test
    fun `fresh host starts empty with zero saturation and no dulled`() {
        val h = InkturquoiseHost()
        assertEquals(InkturquoiseStage.Empty, h.stage)
        assertEquals(0f, h.state.saturation, 1e-4f)
        assertFalse(h.state.dulled)
        assertEquals(0f, h.state.spec.grain, 1e-4f)
        assertEquals(0f, h.state.spec.copperRatio, 1e-4f)
    }

    @Test
    fun `set grain seeds condition and lands ready`() {
        val h = InkturquoiseHost()
        h.dispatch(InkturquoiseEvent.SetGrain(0.5f))
        assertEquals(InkturquoiseStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.grain, 1e-4f)
    }

    @Test
    fun `standard grain and copper compute saturation without dulled`() {
        val h = InkturquoiseHost()
        h.dispatch(InkturquoiseEvent.SetGrain(0.5f))
        h.dispatch(InkturquoiseEvent.SetCopper(0.5f))
        // 0.5×0.35 + 0.5×0.65 = 0.175 + 0.325 = 0.50，不失透。
        assertEquals(0.5f, h.state.saturation, 1e-3f)
        assertFalse(h.state.dulled)
        assertEquals(InkturquoiseStage.Ready, h.stage)
    }

    @Test
    fun `grain below zero clamps to zero and above one clamps to one`() {
        val h = InkturquoiseHost()
        h.dispatch(InkturquoiseEvent.SetGrain(-0.3f))
        assertEquals(0f, h.state.spec.grain, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkturquoiseEvent.SetGrain(1.6f))
        assertEquals(1f, h.state.spec.grain, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `copper below zero clamps to zero and above one clamps to one`() {
        val h = InkturquoiseHost()
        h.dispatch(InkturquoiseEvent.SetGrain(0.5f))
        h.dispatch(InkturquoiseEvent.SetCopper(-0.3f))
        assertEquals(0f, h.state.spec.copperRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkturquoiseEvent.SetCopper(1.6f))
        assertEquals(1f, h.state.spec.copperRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low copper marks dulled and degrades`() {
        val h = InkturquoiseHost()
        h.dispatch(InkturquoiseEvent.SetGrain(0.5f))
        h.dispatch(InkturquoiseEvent.SetCopper(0.05f))
        assertTrue(h.state.dulled)
        assertEquals(1, h.stats.dulledCount)
        assertEquals(InkturquoiseMark.DULLED, h.lastMark)
        assertEquals(InkturquoiseStage.Degraded, h.stage)
    }

    @Test
    fun `copper exactly one tenth does not dull`() {
        val h = InkturquoiseHost()
        h.dispatch(InkturquoiseEvent.SetGrain(0.5f))
        h.dispatch(InkturquoiseEvent.SetCopper(0.1f))
        // 严格小于 0.1 才判失透，临界值 0.1 不判。
        assertFalse(h.state.dulled)
    }

    @Test
    fun `copper nine hundredths dulls`() {
        val h = InkturquoiseHost()
        h.dispatch(InkturquoiseEvent.SetGrain(0.5f))
        h.dispatch(InkturquoiseEvent.SetCopper(0.09f))
        assertTrue(h.state.dulled)
    }

    @Test
    fun `grain event reads back dulled without double counting`() {
        val h = InkturquoiseHost()
        h.dispatch(InkturquoiseEvent.SetGrain(0.5f))
        h.dispatch(InkturquoiseEvent.SetCopper(0.05f))
        h.dispatch(InkturquoiseEvent.SetGrain(0.6f))
        assertTrue(h.state.dulled)
        assertEquals(1, h.stats.dulledCount)
        assertEquals(InkturquoiseMark.PLAIN, h.lastMark)
    }

    @Test
    fun `saturation reaches one at full grain and full copper`() {
        val h = InkturquoiseHost()
        h.dispatch(InkturquoiseEvent.SetGrain(1f))
        h.dispatch(InkturquoiseEvent.SetCopper(1f))
        assertEquals(1f, h.state.saturation, 1e-4f)
        assertTrue(h.state.saturation <= 1f)
    }

    @Test
    fun `saturation stays zero at bare grain and bare copper`() {
        val h = InkturquoiseHost()
        h.dispatch(InkturquoiseEvent.SetGrain(0f))
        h.dispatch(InkturquoiseEvent.SetCopper(0f))
        assertEquals(0f, h.state.saturation, 1e-4f)
        assertTrue(h.state.saturation >= 0f)
    }

    @Test
    fun `repeating same grain and copper is idempotent`() {
        val h = InkturquoiseHost()
        h.dispatch(InkturquoiseEvent.SetGrain(0.5f))
        h.dispatch(InkturquoiseEvent.SetCopper(0.5f))
        h.dispatch(InkturquoiseEvent.SetGrain(0.5f))
        h.dispatch(InkturquoiseEvent.SetCopper(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkturquoiseMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.saturation, 1e-3f)
    }

    @Test
    fun `set copper before grain is rejected and stays empty`() {
        val h = InkturquoiseHost()
        h.dispatch(InkturquoiseEvent.SetCopper(0.5f))
        assertEquals(InkturquoiseStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkturquoiseMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan grain enters failed and later events are rejected`() {
        val h = InkturquoiseHost()
        h.dispatch(InkturquoiseEvent.SetGrain(Float.NaN))
        assertEquals(InkturquoiseStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkturquoiseEvent.SetCopper(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkturquoiseMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite grain enters failed`() {
        val h = InkturquoiseHost()
        h.dispatch(InkturquoiseEvent.SetGrain(Float.POSITIVE_INFINITY))
        assertEquals(InkturquoiseStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `nan copper enters failed`() {
        val h = InkturquoiseHost()
        h.dispatch(InkturquoiseEvent.SetGrain(0.5f))
        h.dispatch(InkturquoiseEvent.SetCopper(Float.NaN))
        assertEquals(InkturquoiseStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkturquoiseHost()
        h.dispatch(InkturquoiseEvent.SetGrain(0.5f))
        h.dispatch(InkturquoiseEvent.SetCopper(0.5f))
        h.dispatch(InkturquoiseEvent.Reset)
        assertEquals(InkturquoiseStage.Empty, h.stage)
        assertEquals(0f, h.state.saturation, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = InkturquoiseHost()
        h.dispatch(InkturquoiseEvent.SetGrain(-0.3f))
        h.dispatch(InkturquoiseEvent.SetGrain(0.5f))
        assertEquals(InkturquoiseStage.Degraded, h.stage)
        assertEquals(0.5f, h.state.spec.grain, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkturquoiseHost()
        h.dispatch(InkturquoiseEvent.SetGrain(-0.3f))
        h.dispatch(InkturquoiseEvent.SetGrain(-0.3f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkturquoiseStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names grain field`() {
        val h = InkturquoiseHost()
        h.dispatch(InkturquoiseEvent.SetGrain(Float.NaN))
        assertTrue(h.reason!!.contains("石粉粒度"))
    }

    @Test
    fun `failed reason names copper field`() {
        val h = InkturquoiseHost()
        h.dispatch(InkturquoiseEvent.SetGrain(0.5f))
        h.dispatch(InkturquoiseEvent.SetCopper(Float.NaN))
        assertTrue(h.reason!!.contains("铜盐比例"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkturquoiseHost()
        h.dispatch(InkturquoiseEvent.SetGrain(Float.POSITIVE_INFINITY))
        h.dispatch(InkturquoiseEvent.Reset)
        assertEquals(InkturquoiseStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkturquoiseMark.PLAIN, h.lastMark)
    }
}
