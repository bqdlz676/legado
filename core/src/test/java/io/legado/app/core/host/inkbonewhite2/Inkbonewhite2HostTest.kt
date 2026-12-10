package io.legado.app.core.host.inkbonewhite2

import io.legado.app.core.host.inkbonewhite2.Inkbonewhite2Event
import io.legado.app.core.host.inkbonewhite2.Inkbonewhite2Host
import io.legado.app.core.host.inkbonewhite2.Inkbonewhite2Mark
import io.legado.app.core.host.inkbonewhite2.Inkbonewhite2Stage
import io.legado.app.core.host.inkbonewhite2.Inkbonewhite2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 骨白状态机单测：正例（灰份石灰比齐备落 Ready、象牙调折算）/ 边界（粉化闸门等号、上下限钳制、
 * 幂等、复位）/ 非法（未设灰份先报石灰比、NaN 与 ±Inf 落 Failed）三类齐，断言均为具体值。
 */
class Inkbonewhite2HostTest {

    private fun host() = Inkbonewhite2Host()

    @Test
    fun `fresh host starts empty with zero ivory and not chalky`() {
        val h = host()
        assertEquals(Inkbonewhite2Stage.Empty, h.stage)
        assertEquals(0f, h.state.ivory, 1e-6f)
        assertFalse(h.state.chalky)
        assertNull(h.reason)
    }

    @Test
    fun `set ash seeds condition and leaves host non empty`() {
        val h = host()
        h.dispatch(Inkbonewhite2Event.SetAsh(10))
        assertTrue(h.stage != Inkbonewhite2Stage.Empty)
        assertEquals(10, h.state.spec.ash)
        assertFalse(h.state.chalky)
    }

    @Test
    fun `full ash and full lime caps ivory at one`() {
        val h = host()
        h.dispatch(Inkbonewhite2Event.SetAsh(20))
        h.dispatch(Inkbonewhite2Event.SetLime(1f))
        // 20/20×0.6 + 1×0.4 = 0.6 + 0.4 = 1.0；1 不高于闸门，不粉化。
        assertEquals(1f, h.state.ivory, 1e-6f)
        assertTrue(h.state.chalky)
        assertEquals(Inkbonewhite2Stage.Degraded, h.stage)
    }

    @Test
    fun `zero ash and zero lime reads zero ivory`() {
        val h = host()
        h.dispatch(Inkbonewhite2Event.SetAsh(0))
        h.dispatch(Inkbonewhite2Event.SetLime(0f))
        assertEquals(0f, h.state.ivory, 1e-6f)
        assertFalse(h.state.chalky)
    }

    @Test
    fun `half ash and half lime land at half ivory`() {
        val h = host()
        h.dispatch(Inkbonewhite2Event.SetAsh(10))
        h.dispatch(Inkbonewhite2Event.SetLime(0.5f))
        // 10/20×0.6 + 0.5×0.4 = 0.3 + 0.2 = 0.5。
        assertEquals(0.5f, h.state.ivory, 1e-6f)
        assertFalse(h.state.chalky)
    }

    @Test
    fun `lime above eighty six hundredths marks chalky`() {
        val h = host()
        h.dispatch(Inkbonewhite2Event.SetAsh(10))
        h.dispatch(Inkbonewhite2Event.SetLime(0.9f))
        assertTrue(h.state.chalky)
        assertEquals(1, h.stats.chalkyCount)
        assertEquals(Inkbonewhite2Mark.CHALKY, h.lastMark)
        assertEquals(Inkbonewhite2Stage.Degraded, h.stage)
    }

    @Test
    fun `re-issuing ash after chalky does not double count`() {
        val h = host()
        h.dispatch(Inkbonewhite2Event.SetAsh(10))
        h.dispatch(Inkbonewhite2Event.SetLime(0.9f))
        assertEquals(1, h.stats.chalkyCount)
        // 同态再发灰份：粉化仍成立，灰份事件只回读，计数不再增加。
        h.dispatch(Inkbonewhite2Event.SetAsh(12))
        assertTrue(h.state.chalky)
        assertEquals(1, h.stats.chalkyCount)
    }

    @Test
    fun `lime at eighty six hundredths stays not chalky`() {
        val h = host()
        h.dispatch(Inkbonewhite2Event.SetAsh(10))
        h.dispatch(Inkbonewhite2Event.SetLime(0.86f))
        assertFalse(h.state.chalky)
        assertEquals(0, h.stats.chalkyCount)
    }

    @Test
    fun `ash below zero clamps to minimum`() {
        val h = host()
        h.dispatch(Inkbonewhite2Event.SetAsh(-3))
        assertEquals(0, h.state.spec.ash)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(Inkbonewhite2Mark.CLAMPED, h.lastMark)
        assertEquals(Inkbonewhite2Stage.Degraded, h.stage)
    }

    @Test
    fun `ash above twenty clamps to maximum`() {
        val h = host()
        h.dispatch(Inkbonewhite2Event.SetAsh(30))
        assertEquals(20, h.state.spec.ash)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `lime below zero clamps to minimum`() {
        val h = host()
        h.dispatch(Inkbonewhite2Event.SetAsh(10))
        h.dispatch(Inkbonewhite2Event.SetLime(-0.2f))
        assertEquals(0f, h.state.spec.limeRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `lime above one clamps to maximum`() {
        val h = host()
        h.dispatch(Inkbonewhite2Event.SetAsh(10))
        h.dispatch(Inkbonewhite2Event.SetLime(1.2f))
        assertEquals(1f, h.state.spec.limeRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `lime before ash is rejected and stays empty`() {
        val h = host()
        h.dispatch(Inkbonewhite2Event.SetLime(0.5f))
        assertEquals(Inkbonewhite2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkbonewhite2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `same ash repeat is idempotent`() {
        val h = host()
        h.dispatch(Inkbonewhite2Event.SetAsh(10))
        h.dispatch(Inkbonewhite2Event.SetLime(0.5f))
        h.dispatch(Inkbonewhite2Event.SetAsh(10))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(0.5f, h.state.ivory, 1e-6f)
    }

    @Test
    fun `same lime repeat is idempotent`() {
        val h = host()
        h.dispatch(Inkbonewhite2Event.SetAsh(10))
        h.dispatch(Inkbonewhite2Event.SetLime(0.5f))
        h.dispatch(Inkbonewhite2Event.SetLime(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.limeRatio, 1e-6f)
    }

    @Test
    fun `first field set alone does not judge chalky`() {
        val h = host()
        h.dispatch(Inkbonewhite2Event.SetAsh(20))
        assertFalse(h.state.chalky)
        assertEquals(0f, h.state.ivory, 1e-6f)
    }

    @Test
    fun `nan lime enters failed and later events are rejected`() {
        val h = host()
        h.dispatch(Inkbonewhite2Event.SetLime(Float.NaN))
        assertEquals(Inkbonewhite2Stage.Failed, h.stage)
        assertEquals(Inkbonewhite2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
        h.dispatch(Inkbonewhite2Event.SetAsh(10))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Inkbonewhite2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite lime enters failed and stays failed`() {
        val h = host()
        h.dispatch(Inkbonewhite2Event.SetLime(Float.POSITIVE_INFINITY))
        assertEquals(Inkbonewhite2Stage.Failed, h.stage)
        assertEquals(Inkbonewhite2Mark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
        h.dispatch(Inkbonewhite2Event.SetLime(0.5f))
        assertEquals(Inkbonewhite2Stage.Failed, h.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = host()
        h.dispatch(Inkbonewhite2Event.SetAsh(30))
        h.dispatch(Inkbonewhite2Event.SetLime(1.2f))
        h.dispatch(Inkbonewhite2Event.Reset)
        assertEquals(Inkbonewhite2Stage.Empty, h.stage)
        assertEquals(0f, h.state.ivory, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `degraded sticky after later plain value`() {
        val h = host()
        h.dispatch(Inkbonewhite2Event.SetAsh(30))
        h.dispatch(Inkbonewhite2Event.SetAsh(10))
        assertEquals(Inkbonewhite2Stage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(Inkbonewhite2Event.SetAsh(10))
        h.dispatch(Inkbonewhite2Event.SetLime(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["successCount"])
        assertTrue(snap.containsKey("chalkyCount"))
        val emptySnap = Inkbonewhite2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names lime field`() {
        val h = host()
        h.dispatch(Inkbonewhite2Event.SetLime(Float.NaN))
        assertTrue(h.reason!!.contains("石灰比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = host()
        h.dispatch(Inkbonewhite2Event.SetAsh(10))
        h.dispatch(Inkbonewhite2Event.SetLime(Float.POSITIVE_INFINITY))
        h.dispatch(Inkbonewhite2Event.Reset)
        assertEquals(Inkbonewhite2Stage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(Inkbonewhite2Mark.PLAIN, h.lastMark)
    }
}
