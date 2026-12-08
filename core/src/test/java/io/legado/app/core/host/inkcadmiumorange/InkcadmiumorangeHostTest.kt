package io.legado.app.core.host.inkcadmiumorange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 镉橙纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkcadmiumorangeHostTest {

    private fun host() = InkcadmiumorangeHost()

    private fun red(h: InkcadmiumorangeHost, v: Float) {
        h.dispatch(CadmiumorangeEvent.SetRed(v))
    }

    private fun yellow(h: InkcadmiumorangeHost, v: Float) {
        h.dispatch(CadmiumorangeEvent.SetYellow(v))
    }

    @Test
    fun `initial state empty with zero heat`() {
        val h = host()
        assertFalse(h.state.muddy)
        assertEquals(0f, h.state.heat, 1e-6f)
        assertEquals(0f, h.state.spec.redShare, 1e-6f)
        assertEquals(0f, h.state.spec.yellowShare, 1e-6f)
        assertEquals(CadmiumorangeStage.Empty, h.stage)
    }

    @Test
    fun `set red ready with plain mark`() {
        val h = host()
        red(h, 0.6f)
        assertEquals(0.6f, h.state.spec.redShare, 1e-6f)
        assertEquals(CadmiumorangeMark.PLAIN, h.lastMark)
        assertEquals(CadmiumorangeStage.Ready, h.stage)
        assertEquals(1, h.stats.successCount)
        assertEquals(0.3f, h.state.heat, 1e-6f)
    }

    @Test
    fun `set yellow ready and keeps balance`() {
        val h = host()
        red(h, 0.6f)
        yellow(h, 0.4f)
        assertEquals(0.4f, h.state.spec.yellowShare, 1e-6f)
        assertFalse(h.state.muddy)
        assertEquals(CadmiumorangeStage.Ready, h.stage)
        assertEquals(0.5f, h.state.heat, 1e-6f)
    }

    @Test
    fun `red above max clamped to one`() {
        val h = host()
        red(h, 1.5f)
        assertEquals(1f, h.state.spec.redShare, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(CadmiumorangeMark.CLAMPED, h.lastMark)
        assertEquals(CadmiumorangeStage.Degraded, h.stage)
    }

    @Test
    fun `red below min clamped to zero`() {
        val h = host()
        red(h, -0.3f)
        assertEquals(0f, h.state.spec.redShare, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(CadmiumorangeStage.Degraded, h.stage)
    }

    @Test
    fun `yellow above max clamped to one`() {
        val h = host()
        red(h, 0.6f)
        yellow(h, 2f)
        assertEquals(1f, h.state.spec.yellowShare, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(CadmiumorangeMark.CLAMPED, h.lastMark)
        assertEquals(CadmiumorangeStage.Degraded, h.stage)
    }

    @Test
    fun `yellow below min clamped to zero`() {
        val h = host()
        red(h, 0.6f)
        yellow(h, -1f)
        assertEquals(0f, h.state.spec.yellowShare, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(CadmiumorangeStage.Degraded, h.stage)
    }

    @Test
    fun `yellow over twice red gets muddy`() {
        val h = host()
        red(h, 0.2f)
        yellow(h, 0.9f)
        assertTrue(h.state.muddy)
        assertEquals(1, h.stats.muddyCount)
        assertEquals(CadmiumorangeMark.MUDDY, h.lastMark)
        assertEquals(CadmiumorangeStage.Degraded, h.stage)
        assertEquals(0.55f, h.state.heat, 1e-6f)
    }

    @Test
    fun `yellow equal twice red stays clear`() {
        val h = host()
        red(h, 0.3f)
        yellow(h, 0.6f)
        assertFalse(h.state.muddy)
        assertEquals(0, h.stats.muddyCount)
        assertEquals(CadmiumorangeStage.Ready, h.stage)
        assertEquals(0.45f, h.state.heat, 1e-6f)
    }

    @Test
    fun `repeat same values idempotent`() {
        val h = host()
        red(h, 0.6f)
        yellow(h, 0.4f)
        red(h, 0.6f)
        assertEquals(1, h.stats.idempotentCount)
        // red、yellow 两条非幂等成功各 +1；幂等早退不计 success（Host.kt:118）→ 2
        assertEquals(2, h.stats.successCount)
        assertEquals(CadmiumorangeMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `yellow before red rejected stays empty`() {
        val h = host()
        yellow(h, 0.5f)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(CadmiumorangeMark.REJECTED, h.lastMark)
        assertEquals(CadmiumorangeStage.Empty, h.stage)
    }

    @Test
    fun `nan red fails invalid`() {
        val h = host()
        red(h, Float.NaN)
        assertEquals(CadmiumorangeMark.INVALID, h.lastMark)
        assertEquals(CadmiumorangeStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite yellow fails invalid`() {
        val h = host()
        red(h, 0.6f)
        yellow(h, Float.POSITIVE_INFINITY)
        assertEquals(CadmiumorangeStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset restores empty and keeps totals`() {
        val h = host()
        red(h, 0.2f)
        yellow(h, 0.9f)
        h.dispatch(CadmiumorangeEvent.Reset)
        assertFalse(h.state.muddy)
        assertEquals(0f, h.state.heat, 1e-6f)
        assertEquals(CadmiumorangeStage.Empty, h.stage)
        assertEquals(3, h.stats.eventTotal)
    }

    @Test
    fun `snapshot keeps zero placeholders and keys`() {
        val h = host()
        red(h, 0.6f)
        val snap = h.stats.snapshot()
        assertEquals(0, snap["muddyCount"])
        assertEquals(0, snap["idempotentCount"])
        assertTrue(snap.containsKey("clampedCount"))
        assertTrue(snap.containsKey("successCount"))
    }

    @Test
    fun `failed reason names red field`() {
        val h = host()
        red(h, Float.NaN)
        assertTrue(h.reason!!.contains("镉红"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = host()
        red(h, 0.6f)
        yellow(h, Float.POSITIVE_INFINITY)
        h.dispatch(CadmiumorangeEvent.Reset)
        assertEquals(CadmiumorangeStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(CadmiumorangeMark.PLAIN, h.lastMark)
    }
}
