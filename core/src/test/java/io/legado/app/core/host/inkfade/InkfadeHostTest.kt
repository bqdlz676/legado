package io.legado.app.core.host.inkfade

import io.legado.app.core.host.inkfade.InkfadeEvent
import io.legado.app.core.host.inkfade.InkfadeHost
import io.legado.app.core.host.inkfade.InkfadeMark
import io.legado.app.core.host.inkfade.InkfadeStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨晕衰减宿主单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkfadeHostTest {

    @Test
    fun `fresh host starts empty with zero opacity`() {
        val h = InkfadeHost()
        assertEquals(InkfadeStage.Empty, h.stage)
        assertEquals(0, h.state.opacity)
        assertEquals(0, h.state.radius)
        assertFalse(h.state.expired)
    }

    @Test
    fun `fresh fade keeps full radius and opacity at birth`() {
        val h = InkfadeHost()
        h.dispatch(InkfadeEvent.StartFade(initialRadius = 800, bornAtMs = 1000L))
        assertEquals(InkfadeStage.Ready, h.stage)
        assertEquals(800, h.state.radius)
        assertEquals(1000, h.state.opacity)
        assertEquals(0L, h.state.elapsedMs)
        assertFalse(h.state.expired)
    }

    @Test
    fun `tick halfway decays radius and opacity by quarter`() {
        val h = InkfadeHost()
        h.dispatch(InkfadeEvent.StartFade(initialRadius = 800, bornAtMs = 1000L))
        h.dispatch(InkfadeEvent.Tick(nowMs = 1500L))
        assertEquals(500L, h.state.elapsedMs)
        assertEquals(600, h.state.radius)
        assertEquals(750, h.state.opacity)
        assertFalse(h.state.expired)
    }

    @Test
    fun `tick after full duration expires at zero`() {
        val h = InkfadeHost()
        h.dispatch(InkfadeEvent.StartFade(initialRadius = 800, bornAtMs = 1000L))
        h.dispatch(InkfadeEvent.Tick(nowMs = 3000L))
        assertEquals(2000L, h.state.elapsedMs)
        assertEquals(0, h.state.radius)
        assertEquals(0, h.state.opacity)
        assertTrue(h.state.expired)
    }

    @Test
    fun `radius above two thousand clamps to max`() {
        val h = InkfadeHost()
        h.dispatch(InkfadeEvent.StartFade(initialRadius = 3000, bornAtMs = 0L))
        assertEquals(2000, h.state.initialRadius)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkfadeStage.Degraded, h.stage)
    }

    @Test
    fun `radius below one clamps to one`() {
        val h = InkfadeHost()
        h.dispatch(InkfadeEvent.StartFade(initialRadius = -10, bornAtMs = 0L))
        assertEquals(1, h.state.initialRadius)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `radius beyond hard boundary fails host`() {
        val h = InkfadeHost()
        h.dispatch(InkfadeEvent.StartFade(initialRadius = 2_000_000, bornAtMs = 0L))
        assertEquals(InkfadeStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `tick before start is rejected`() {
        val h = InkfadeHost()
        h.dispatch(InkfadeEvent.Tick(nowMs = 100L))
        assertEquals(InkfadeStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `identical repeat start is idempotent`() {
        val h = InkfadeHost()
        h.dispatch(InkfadeEvent.StartFade(initialRadius = 500, bornAtMs = 200L))
        h.dispatch(InkfadeEvent.StartFade(initialRadius = 500, bornAtMs = 200L))
        assertEquals(InkfadeMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `clock backwards clamps elapsed to zero and degrades`() {
        val h = InkfadeHost()
        h.dispatch(InkfadeEvent.StartFade(initialRadius = 500, bornAtMs = 1000L))
        h.dispatch(InkfadeEvent.Tick(nowMs = 500L))
        assertEquals(0L, h.state.elapsedMs)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkfadeStage.Degraded, h.stage)
    }

    @Test
    fun `opacity stays within zero to thousand across ticks`() {
        val h = InkfadeHost()
        h.dispatch(InkfadeEvent.StartFade(initialRadius = 1200, bornAtMs = 0L))
        listOf(250L, 750L, 1200L, 2000L, 2600L).forEach { now ->
            h.dispatch(InkfadeEvent.Tick(nowMs = now))
            assertTrue(h.state.opacity >= 0)
            assertTrue(h.state.opacity <= 1000)
        }
    }

    @Test
    fun `reset returns to empty and clears fade`() {
        val h = InkfadeHost()
        h.dispatch(InkfadeEvent.StartFade(initialRadius = 300, bornAtMs = 0L))
        h.dispatch(InkfadeEvent.Tick(nowMs = 400L))
        h.dispatch(InkfadeEvent.Reset)
        assertEquals(InkfadeStage.Empty, h.stage)
        assertEquals(0, h.state.radius)
        assertEquals(0, h.state.opacity)
        assertFalse(h.state.expired)
    }

    @Test
    fun `failed host rejects later ticks`() {
        val h = InkfadeHost()
        h.dispatch(InkfadeEvent.StartFade(initialRadius = 2_000_000, bornAtMs = 0L))
        h.dispatch(InkfadeEvent.Tick(nowMs = 100L))
        assertEquals(InkfadeStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `failed reason names radius field`() {
        val h = InkfadeHost()
        h.dispatch(InkfadeEvent.StartFade(initialRadius = 2_000_000, bornAtMs = 0L))
        assertTrue(h.reason.contains("初始半径"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkfadeHost()
        h.dispatch(InkfadeEvent.StartFade(initialRadius = 2_000_000, bornAtMs = 0L))
        h.dispatch(InkfadeEvent.Reset)
        assertEquals(InkfadeStage.Empty, h.stage)
        assertEquals("", h.reason)
        assertEquals(InkfadeMark.PLAIN, h.lastMark)
    }
}
