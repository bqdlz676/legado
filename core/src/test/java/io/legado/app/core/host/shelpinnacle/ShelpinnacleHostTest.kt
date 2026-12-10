package io.legado.app.core.host.shelpinnacle

import io.legado.app.core.host.shelpinnacle.ShelpinnacleEvent
import io.legado.app.core.host.shelpinnacle.ShelpinnacleHost
import io.legado.app.core.host.shelpinnacle.ShelpinnacleMark
import io.legado.app.core.host.shelpinnacle.ShelpinnacleStage
import io.legado.app.core.host.shelpinnacle.ShelpinnacleStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架尖塔顶状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelpinnacleHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ShelpinnacleHost()
        assertEquals(ShelpinnacleStage.Empty, h.stage)
        assertEquals(0f, h.state.soaring, 1e-4f)
        assertFalse(h.state.unstable)
    }

    @Test
    fun `set tiers and taper yields ready moderate soaring`() {
        val h = ShelpinnacleHost()
        h.dispatch(ShelpinnacleEvent.SetTiers(8))
        h.dispatch(ShelpinnacleEvent.SetTaper(0.5f))
        assertEquals(ShelpinnacleStage.Ready, h.stage)
        assertEquals(0.75f, h.state.soaring, 1e-4f)
        assertFalse(h.state.unstable)
    }

    @Test
    fun `soaring caps at one when tier full and taper high`() {
        val h = ShelpinnacleHost()
        h.dispatch(ShelpinnacleEvent.SetTiers(8))
        h.dispatch(ShelpinnacleEvent.SetTaper(1f))
        assertEquals(1.0f, h.state.soaring, 1e-4f)
    }

    @Test
    fun `tiers below min and above max are clamped and degraded`() {
        val h = ShelpinnacleHost()
        h.dispatch(ShelpinnacleEvent.SetTiers(-5))
        assertEquals(1, h.state.spec.tierCount)
        h.dispatch(ShelpinnacleEvent.SetTiers(9))
        assertEquals(8, h.state.spec.tierCount)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelpinnacleStage.Degraded, h.stage)
    }

    @Test
    fun `taper below min and above max are clamped and degraded`() {
        val h = ShelpinnacleHost()
        h.dispatch(ShelpinnacleEvent.SetTiers(5))
        h.dispatch(ShelpinnacleEvent.SetTaper(0.05f))
        assertEquals(0.1f, h.state.spec.taperRatio, 1e-4f)
        h.dispatch(ShelpinnacleEvent.SetTaper(1.2f))
        assertEquals(1f, h.state.spec.taperRatio, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelpinnacleStage.Degraded, h.stage)
    }

    @Test
    fun `high taper marks unstable and degrades`() {
        val h = ShelpinnacleHost()
        h.dispatch(ShelpinnacleEvent.SetTiers(5))
        h.dispatch(ShelpinnacleEvent.SetTaper(0.9f))
        assertTrue(h.state.unstable)
        assertEquals(1, h.stats.unstableCount)
        assertEquals(ShelpinnacleMark.UNSTABLE, h.lastMark)
        assertEquals(ShelpinnacleStage.Degraded, h.stage)
    }

    @Test
    fun `unstable boundary excludes exactly eighty five taper`() {
        val h = ShelpinnacleHost()
        h.dispatch(ShelpinnacleEvent.SetTiers(5))
        h.dispatch(ShelpinnacleEvent.SetTaper(0.85f))
        assertFalse(h.state.unstable)
    }

    @Test
    fun `just above unstable boundary marks unstable`() {
        val h = ShelpinnacleHost()
        h.dispatch(ShelpinnacleEvent.SetTiers(5))
        h.dispatch(ShelpinnacleEvent.SetTaper(0.86f))
        assertTrue(h.state.unstable)
    }

    @Test
    fun `repeated identical tiers is idempotent`() {
        val h = ShelpinnacleHost()
        h.dispatch(ShelpinnacleEvent.SetTiers(5))
        h.dispatch(ShelpinnacleEvent.SetTaper(0.5f))
        h.dispatch(ShelpinnacleEvent.SetTiers(5))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelpinnacleMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical taper is idempotent`() {
        val h = ShelpinnacleHost()
        h.dispatch(ShelpinnacleEvent.SetTiers(5))
        h.dispatch(ShelpinnacleEvent.SetTaper(0.5f))
        h.dispatch(ShelpinnacleEvent.SetTaper(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelpinnacleMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting taper before tiers stays empty and rejected`() {
        val h = ShelpinnacleHost()
        h.dispatch(ShelpinnacleEvent.SetTaper(0.5f))
        assertEquals(ShelpinnacleStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelpinnacleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelpinnacleHost()
        h.dispatch(ShelpinnacleEvent.SetTiers(5))
        h.dispatch(ShelpinnacleEvent.SetTaper(0.5f))
        h.dispatch(ShelpinnacleEvent.Reset)
        assertEquals(ShelpinnacleStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite taper enters failed and later events are rejected`() {
        val h = ShelpinnacleHost()
        h.dispatch(ShelpinnacleEvent.SetTiers(5))
        h.dispatch(ShelpinnacleEvent.SetTaper(Float.NaN))
        assertEquals(ShelpinnacleStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelpinnacleEvent.SetTaper(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelpinnacleMark.REJECTED, h.lastMark)
    }

    @Test
    fun `min tier and min taper keep soaring at low value`() {
        val h = ShelpinnacleHost()
        h.dispatch(ShelpinnacleEvent.SetTiers(1))
        h.dispatch(ShelpinnacleEvent.SetTaper(0.1f))
        assertEquals(0.1125f, h.state.soaring, 1e-4f)
        assertFalse(h.state.unstable)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelpinnacleHost()
        h.dispatch(ShelpinnacleEvent.SetTiers(9))
        h.dispatch(ShelpinnacleEvent.SetTaper(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelpinnacleStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：塔级等于下限 1 不钳制，回读 1，clampedCount=0。
    @Test
    fun `tiers at lower bound stays one without clamp`() {
        val h = ShelpinnacleHost()
        h.dispatch(ShelpinnacleEvent.SetTiers(1))
        h.dispatch(ShelpinnacleEvent.SetTaper(0.5f))
        assertEquals(1, h.state.spec.tierCount)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：收分率等于上限 1 不钳制，回读 1，clampedCount=0。
    @Test
    fun `taper at upper bound stays one without clamp`() {
        val h = ShelpinnacleHost()
        h.dispatch(ShelpinnacleEvent.SetTiers(5))
        h.dispatch(ShelpinnacleEvent.SetTaper(1f))
        assertEquals(1f, h.state.spec.taperRatio, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
