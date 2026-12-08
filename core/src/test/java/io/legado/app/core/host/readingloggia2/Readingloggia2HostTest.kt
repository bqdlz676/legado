package io.legado.app.core.host.readingloggia2

import io.legado.app.core.host.readingloggia2.Readingloggia2Event
import io.legado.app.core.host.readingloggia2.Readingloggia2Host
import io.legado.app.core.host.readingloggia2.Readingloggia2Mark
import io.legado.app.core.host.readingloggia2.Readingloggia2Stage
import io.legado.app.core.host.readingloggia2.Readingloggia2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读外廊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class Readingloggia2HostTest {

    @Test
    fun `fresh host starts empty with zero shade and no exposure`() {
        val h = Readingloggia2Host()
        assertEquals(Readingloggia2Stage.Empty, h.stage)
        assertEquals(0f, h.state.sunShade, 1e-4f)
        assertFalse(h.state.exposedToSun)
    }

    @Test
    fun `set spacing seeds condition and leaves host non empty`() {
        val h = Readingloggia2Host()
        h.dispatch(Readingloggia2Event.SetSpacing(900f))
        assertTrue(h.stage != Readingloggia2Stage.Empty)
        assertEquals(900f, h.state.spec.pillarSpacingDp, 1e-4f)
    }

    @Test
    fun `narrow spacing and high cornice reach full shade without exposure`() {
        val h = Readingloggia2Host()
        h.dispatch(Readingloggia2Event.SetSpacing(300f))
        h.dispatch(Readingloggia2Event.SetCornice(1800f))
        // (1 − 300/1500)×0.6 + 1800/1800×0.4 = 0.48 + 0.4 = 0.88，不判曝晒。
        assertEquals(0.88f, h.state.sunShade, 1e-3f)
        assertFalse(h.state.exposedToSun)
        assertEquals(Readingloggia2Stage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `wide spacing and low cornice are flagged exposed`() {
        val h = Readingloggia2Host()
        h.dispatch(Readingloggia2Event.SetSpacing(1500f))
        h.dispatch(Readingloggia2Event.SetCornice(400f))
        // 0×0.6 + 400/1800×0.4 ≈ 0.0889，低于 0.3 判曝晒。
        assertEquals(0.0889f, h.state.sunShade, 1e-3f)
        assertTrue(h.state.exposedToSun)
        assertEquals(1, h.stats.exposedCount)
        assertEquals(Readingloggia2Mark.EXPOSED, h.lastMark)
        assertEquals(Readingloggia2Stage.Degraded, h.stage)
    }

    @Test
    fun `shade exactly thirty does not expose`() {
        val h = Readingloggia2Host()
        h.dispatch(Readingloggia2Event.SetSpacing(1500f))
        h.dispatch(Readingloggia2Event.SetCornice(1350f))
        // 1350/1800×0.4 = 0.3；闸门严格小于，等号不成立。
        assertEquals(0.3f, h.state.sunShade, 1e-3f)
        assertFalse(h.state.exposedToSun)
    }

    @Test
    fun `shade just below thirty exposes`() {
        val h = Readingloggia2Host()
        h.dispatch(Readingloggia2Event.SetSpacing(1500f))
        h.dispatch(Readingloggia2Event.SetCornice(1200f))
        // 1200/1800×0.4 ≈ 0.2667，低于 0.3 判曝晒。
        assertEquals(0.2667f, h.state.sunShade, 1e-3f)
        assertTrue(h.state.exposedToSun)
        assertEquals(1, h.stats.exposedCount)
    }

    @Test
    fun `spacing below three hundred clamps to three hundred and counts clamped`() {
        val h = Readingloggia2Host()
        h.dispatch(Readingloggia2Event.SetSpacing(100f))
        assertEquals(300f, h.state.spec.pillarSpacingDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(Readingloggia2Mark.CLAMPED, h.lastMark)
        assertEquals(Readingloggia2Stage.Degraded, h.stage)
    }

    @Test
    fun `spacing above fifteen hundred clamps to fifteen hundred`() {
        val h = Readingloggia2Host()
        h.dispatch(Readingloggia2Event.SetSpacing(2000f))
        assertEquals(1500f, h.state.spec.pillarSpacingDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `cornice below four hundred clamps to four hundred`() {
        val h = Readingloggia2Host()
        h.dispatch(Readingloggia2Event.SetSpacing(900f))
        h.dispatch(Readingloggia2Event.SetCornice(200f))
        assertEquals(400f, h.state.spec.corniceHeightDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(Readingloggia2Mark.CLAMPED, h.lastMark)
    }

    @Test
    fun `cornice above eighteen hundred clamps to eighteen hundred`() {
        val h = Readingloggia2Host()
        h.dispatch(Readingloggia2Event.SetSpacing(900f))
        h.dispatch(Readingloggia2Event.SetCornice(2200f))
        assertEquals(1800f, h.state.spec.corniceHeightDp, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same spacing and cornice is idempotent`() {
        val h = Readingloggia2Host()
        h.dispatch(Readingloggia2Event.SetSpacing(900f))
        h.dispatch(Readingloggia2Event.SetCornice(900f))
        h.dispatch(Readingloggia2Event.SetSpacing(900f))
        h.dispatch(Readingloggia2Event.SetCornice(900f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(Readingloggia2Mark.IDEMPOTENT, h.lastMark)
        // (1 − 900/1500)×0.6 + 900/1800×0.4 = 0.24 + 0.2 = 0.44。
        assertEquals(0.44f, h.state.sunShade, 1e-3f)
    }

    @Test
    fun `cornice before spacing is rejected and stays empty`() {
        val h = Readingloggia2Host()
        h.dispatch(Readingloggia2Event.SetCornice(900f))
        assertEquals(Readingloggia2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Readingloggia2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite spacing enters failed and later events are rejected`() {
        val h = Readingloggia2Host()
        h.dispatch(Readingloggia2Event.SetSpacing(900f))
        h.dispatch(Readingloggia2Event.SetSpacing(Float.NaN))
        assertEquals(Readingloggia2Stage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(Readingloggia2Event.SetSpacing(1500f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Readingloggia2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite spacing enters failed`() {
        val h = Readingloggia2Host()
        h.dispatch(Readingloggia2Event.SetSpacing(Float.POSITIVE_INFINITY))
        assertEquals(Readingloggia2Stage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = Readingloggia2Host()
        h.dispatch(Readingloggia2Event.SetSpacing(300f))
        h.dispatch(Readingloggia2Event.SetCornice(1800f))
        h.dispatch(Readingloggia2Event.Reset)
        assertEquals(Readingloggia2Stage.Empty, h.stage)
        assertEquals(0f, h.state.sunShade, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = Readingloggia2Host()
        h.dispatch(Readingloggia2Event.SetSpacing(100f))
        h.dispatch(Readingloggia2Event.SetSpacing(900f))
        assertEquals(Readingloggia2Stage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = Readingloggia2Host()
        h.dispatch(Readingloggia2Event.SetSpacing(100f))
        h.dispatch(Readingloggia2Event.SetCornice(900f))
        h.dispatch(Readingloggia2Event.SetCornice(900f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = Readingloggia2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：设柱距 + 设檐口高两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = Readingloggia2Host()
        h.dispatch(Readingloggia2Event.SetSpacing(900f))
        h.dispatch(Readingloggia2Event.SetCornice(900f))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设柱距下限 300、檐口高未设取 400，遮阳度 = (1-300/1500)×0.6 + 400/1800×0.4 ≈ 0.5689，未设檐高不判曝晒。
    @Test
    fun `spacing only blends minimum height part`() {
        val h = Readingloggia2Host()
        h.dispatch(Readingloggia2Event.SetSpacing(300f))
        assertEquals(0.5689f, h.state.sunShade, 1e-3f)
        assertFalse(h.state.exposedToSun)
    }
}
