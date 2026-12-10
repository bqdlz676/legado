package io.legado.app.core.host.inkindigo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 靛青墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkindigoHostTest {

    @Test
    fun `fresh host starts empty with zero purity and no grey`() {
        val h = InkindigoHost()
        assertEquals(InkindigoStage.Empty, h.stage)
        assertEquals(0f, h.state.purity, 1e-4f)
        assertFalse(h.state.greyish)
    }

    @Test
    fun `set ferment seeds condition and lands ready`() {
        val h = InkindigoHost()
        h.dispatch(InkindigoEvent.SetFerment(0.5f))
        assertEquals(InkindigoStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.fermentRatio, 1e-4f)
    }

    @Test
    fun `standard ferment and ideal lime compute purity`() {
        val h = InkindigoHost()
        h.dispatch(InkindigoEvent.SetFerment(0.5f))
        h.dispatch(InkindigoEvent.SetLime(0.4f))
        // 0.5×0.6 + (1-0)×0.4 = 0.3 + 0.4 = 0.7，不判发灰。
        assertEquals(0.7f, h.state.purity, 1e-4f)
        assertFalse(h.state.greyish)
        assertEquals(InkindigoStage.Ready, h.stage)
    }

    @Test
    fun `ferment below zero clamps to zero and above one clamps to one`() {
        val h = InkindigoHost()
        h.dispatch(InkindigoEvent.SetFerment(-0.2f))
        assertEquals(0f, h.state.spec.fermentRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkindigoEvent.SetFerment(1.5f))
        assertEquals(1f, h.state.spec.fermentRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `lime below zero clamps to zero and above one clamps to one`() {
        val h = InkindigoHost()
        h.dispatch(InkindigoEvent.SetFerment(0.5f))
        h.dispatch(InkindigoEvent.SetLime(-0.1f))
        assertEquals(0f, h.state.spec.limeRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkindigoEvent.SetLime(1.3f))
        assertEquals(1f, h.state.spec.limeRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `lime above point eight marks greyish and degrades`() {
        val h = InkindigoHost()
        h.dispatch(InkindigoEvent.SetFerment(0.5f))
        h.dispatch(InkindigoEvent.SetLime(0.9f))
        assertTrue(h.state.greyish)
        assertEquals(1, h.stats.greyishCount)
        assertEquals(InkindigoMark.GREYISH, h.lastMark)
        assertEquals(InkindigoStage.Degraded, h.stage)
    }

    @Test
    fun `re-issuing ferment after greyish does not double count`() {
        val h = InkindigoHost()
        h.dispatch(InkindigoEvent.SetFerment(0.5f))
        h.dispatch(InkindigoEvent.SetLime(0.9f))
        assertEquals(1, h.stats.greyishCount)
        // 同态再发发酵度：发灰仍成立，发酵度事件只回读，计数不再增加。
        h.dispatch(InkindigoEvent.SetFerment(0.6f))
        assertTrue(h.state.greyish)
        assertEquals(1, h.stats.greyishCount)
    }

    @Test
    fun `lime exactly point eight does not grey`() {
        val h = InkindigoHost()
        h.dispatch(InkindigoEvent.SetFerment(0.5f))
        h.dispatch(InkindigoEvent.SetLime(0.8f))
        assertFalse(h.state.greyish)
        assertEquals(InkindigoMark.PLAIN, h.lastMark)
    }

    @Test
    fun `full ferment and ideal lime yield full purity`() {
        val h = InkindigoHost()
        h.dispatch(InkindigoEvent.SetFerment(1f))
        h.dispatch(InkindigoEvent.SetLime(0.4f))
        assertEquals(1f, h.state.purity, 1e-4f)
        assertFalse(h.state.greyish)
    }

    @Test
    fun `lime far from ideal lowers purity`() {
        val h = InkindigoHost()
        h.dispatch(InkindigoEvent.SetFerment(1f))
        h.dispatch(InkindigoEvent.SetLime(1f))
        // 1×0.6 + (1-0.6)×0.4 = 0.6 + 0.16 = 0.76。
        assertEquals(0.76f, h.state.purity, 1e-4f)
    }

    @Test
    fun `repeating same ferment and lime is idempotent`() {
        val h = InkindigoHost()
        h.dispatch(InkindigoEvent.SetFerment(0.5f))
        h.dispatch(InkindigoEvent.SetLime(0.4f))
        h.dispatch(InkindigoEvent.SetFerment(0.5f))
        h.dispatch(InkindigoEvent.SetLime(0.4f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkindigoMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.7f, h.state.purity, 1e-4f)
    }

    @Test
    fun `set lime before ferment is rejected and stays empty`() {
        val h = InkindigoHost()
        h.dispatch(InkindigoEvent.SetLime(0.4f))
        assertEquals(InkindigoStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkindigoMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite ferment enters failed and later events are rejected`() {
        val h = InkindigoHost()
        h.dispatch(InkindigoEvent.SetFerment(Float.NaN))
        assertEquals(InkindigoStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkindigoEvent.SetLime(0.4f))
        // fail() 自身计 rejectedCount+1；其后 Failed 态 reject 再 +1，共 2
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(InkindigoMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkindigoHost()
        h.dispatch(InkindigoEvent.SetFerment(0.5f))
        h.dispatch(InkindigoEvent.SetLime(0.4f))
        h.dispatch(InkindigoEvent.Reset)
        assertEquals(InkindigoStage.Empty, h.stage)
        assertEquals(0f, h.state.purity, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkindigoHost()
        h.dispatch(InkindigoEvent.SetFerment(-0.2f))
        h.dispatch(InkindigoEvent.SetFerment(-0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkindigoStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names ferment field`() {
        val h = InkindigoHost()
        h.dispatch(InkindigoEvent.SetFerment(Float.NaN))
        assertTrue(h.reason!!.contains("发酵度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkindigoHost()
        h.dispatch(InkindigoEvent.SetFerment(Float.POSITIVE_INFINITY))
        h.dispatch(InkindigoEvent.Reset)
        assertEquals(InkindigoStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkindigoMark.PLAIN, h.lastMark)
    }
}
