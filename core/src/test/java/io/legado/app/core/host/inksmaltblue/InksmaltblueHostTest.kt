package io.legado.app.core.host.inksmaltblue

import io.legado.app.core.host.inksmaltblue.InksmaltblueEvent
import io.legado.app.core.host.inksmaltblue.InksmaltblueHost
import io.legado.app.core.host.inksmaltblue.InksmaltblueMark
import io.legado.app.core.host.inksmaltblue.InksmaltblueStage
import io.legado.app.core.host.inksmaltblue.InksmaltblueStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 钴玻璃蓝状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InksmaltblueHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = InksmaltblueHost()
        assertEquals(InksmaltblueStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-4f)
        assertFalse(h.state.settling)
    }

    @Test
    fun `set grain and oil yields ready depth zero five`() {
        val h = InksmaltblueHost()
        h.dispatch(InksmaltblueEvent.SetGrain(0.5f))
        h.dispatch(InksmaltblueEvent.SetOil(0.5f))
        assertEquals(InksmaltblueStage.Ready, h.stage)
        assertEquals(0.5f, h.state.depth, 1e-4f)
        assertFalse(h.state.settling)
    }

    @Test
    fun `depth caps at one`() {
        val h = InksmaltblueHost()
        h.dispatch(InksmaltblueEvent.SetGrain(0f))
        h.dispatch(InksmaltblueEvent.SetOil(1f))
        assertEquals(1.0f, h.state.depth, 1e-4f)
        assertFalse(h.state.settling)
    }

    @Test
    fun `grain below min and above max are clamped and degraded`() {
        val h = InksmaltblueHost()
        h.dispatch(InksmaltblueEvent.SetGrain(-0.2f))
        assertEquals(0f, h.state.spec.glassGrain, 1e-4f)
        h.dispatch(InksmaltblueEvent.SetGrain(1.2f))
        assertEquals(1f, h.state.spec.glassGrain, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InksmaltblueStage.Degraded, h.stage)
    }

    @Test
    fun `oil below min and above max are clamped and degraded`() {
        val h = InksmaltblueHost()
        h.dispatch(InksmaltblueEvent.SetGrain(0.5f))
        h.dispatch(InksmaltblueEvent.SetOil(-0.1f))
        assertEquals(0f, h.state.spec.oilLoad, 1e-4f)
        h.dispatch(InksmaltblueEvent.SetOil(1.1f))
        assertEquals(1f, h.state.spec.oilLoad, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InksmaltblueStage.Degraded, h.stage)
    }

    @Test
    fun `high oil settles and degrades`() {
        val h = InksmaltblueHost()
        h.dispatch(InksmaltblueEvent.SetGrain(0.5f))
        h.dispatch(InksmaltblueEvent.SetOil(0.9f))
        assertTrue(h.state.settling)
        assertEquals(1, h.stats.settlingCount)
        assertEquals(InksmaltblueMark.SETTLING, h.lastMark)
        assertEquals(InksmaltblueStage.Degraded, h.stage)
    }

    @Test
    fun `settling boundary excludes exactly zero seven five`() {
        val h = InksmaltblueHost()
        h.dispatch(InksmaltblueEvent.SetGrain(0.5f))
        h.dispatch(InksmaltblueEvent.SetOil(0.75f))
        assertFalse(h.state.settling)
        assertEquals(0, h.stats.settlingCount)
    }

    @Test
    fun `repeated identical grain is idempotent`() {
        val h = InksmaltblueHost()
        h.dispatch(InksmaltblueEvent.SetGrain(0.5f))
        h.dispatch(InksmaltblueEvent.SetOil(0.5f))
        h.dispatch(InksmaltblueEvent.SetGrain(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InksmaltblueMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical oil is idempotent`() {
        val h = InksmaltblueHost()
        h.dispatch(InksmaltblueEvent.SetGrain(0.5f))
        h.dispatch(InksmaltblueEvent.SetOil(0.5f))
        h.dispatch(InksmaltblueEvent.SetOil(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InksmaltblueMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting oil before grain stays empty`() {
        val h = InksmaltblueHost()
        h.dispatch(InksmaltblueEvent.SetOil(0.5f))
        assertEquals(InksmaltblueStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InksmaltblueMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InksmaltblueHost()
        h.dispatch(InksmaltblueEvent.SetGrain(0.5f))
        h.dispatch(InksmaltblueEvent.SetOil(0.5f))
        h.dispatch(InksmaltblueEvent.Reset)
        assertEquals(InksmaltblueStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite grain enters failed and later events rejected`() {
        val h = InksmaltblueHost()
        h.dispatch(InksmaltblueEvent.SetGrain(Float.POSITIVE_INFINITY))
        assertEquals(InksmaltblueStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InksmaltblueEvent.SetGrain(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InksmaltblueMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan oil enters failed`() {
        val h = InksmaltblueHost()
        h.dispatch(InksmaltblueEvent.SetOil(Float.NaN))
        assertEquals(InksmaltblueStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InksmaltblueHost()
        h.dispatch(InksmaltblueEvent.SetGrain(1.2f))
        h.dispatch(InksmaltblueEvent.SetOil(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InksmaltblueStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names grain field`() {
        val h = InksmaltblueHost()
        h.dispatch(InksmaltblueEvent.SetGrain(Float.NaN))
        val reason = requireNotNull(h.reason) { "failed reason names grain field 用例应产出 reason" }
        assertTrue(reason.contains("玻璃粉粗细"))
    }

    @Test
    fun `failed reason names oil field`() {
        val h = InksmaltblueHost()
        h.dispatch(InksmaltblueEvent.SetOil(Float.NaN))
        val reason = requireNotNull(h.reason) { "failed reason names oil field 用例应产出 reason" }
        assertTrue(reason.contains("油量"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InksmaltblueHost()
        h.dispatch(InksmaltblueEvent.SetGrain(Float.POSITIVE_INFINITY))
        h.dispatch(InksmaltblueEvent.Reset)
        assertEquals(InksmaltblueStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InksmaltblueMark.PLAIN, h.lastMark)
    }
}
