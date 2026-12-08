package io.legado.app.core.host.inkblank

import io.legado.app.core.host.inkblank.InkblankEvent
import io.legado.app.core.host.inkblank.InkblankHost
import io.legado.app.core.host.inkblank.InkblankMark
import io.legado.app.core.host.inkblank.InkblankReason
import io.legado.app.core.host.inkblank.InkblankStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态评估宿主单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkblankHostTest {

    @Test
    fun `fresh host starts empty with none copy key`() {
        val h = InkblankHost()
        assertEquals(InkblankStage.Empty, h.stage)
        assertEquals("ink.blank.none", h.state.copyKey)
        assertEquals("ink.blank.none.hint", h.state.hintKey)
    }

    @Test
    fun `healthy parameters land ready with none reason`() {
        val h = InkblankHost()
        h.dispatch(InkblankEvent.Assess(particleCount = 8, strength = 300, width = 400, height = 300))
        assertEquals(InkblankStage.Ready, h.stage)
        assertEquals(InkblankReason.NONE, h.state.reason)
        assertEquals(120_000, h.state.canvasArea)
    }

    @Test
    fun `zero particles maps to zero particles copy`() {
        val h = InkblankHost()
        h.dispatch(InkblankEvent.Assess(particleCount = 0, strength = 300, width = 400, height = 300))
        assertEquals(InkblankStage.Degraded, h.stage)
        assertEquals(InkblankReason.ZERO_PARTICLES, h.state.reason)
        assertEquals("ink.blank.zero_particles", h.state.copyKey)
        assertEquals("ink.blank.zero_particles.hint", h.state.hintKey)
    }

    @Test
    fun `zero strength maps to zero strength copy`() {
        val h = InkblankHost()
        h.dispatch(InkblankEvent.Assess(particleCount = 8, strength = 0, width = 400, height = 300))
        assertEquals(InkblankReason.ZERO_STRENGTH, h.state.reason)
        assertEquals("ink.blank.zero_strength", h.state.copyKey)
        assertEquals("ink.blank.zero_strength.hint", h.state.hintKey)
    }

    @Test
    fun `tiny canvas maps to tiny canvas copy`() {
        val h = InkblankHost()
        h.dispatch(InkblankEvent.Assess(particleCount = 8, strength = 300, width = 5, height = 5))
        assertEquals(InkblankReason.TINY_CANVAS, h.state.reason)
        assertEquals(25, h.state.canvasArea)
        assertEquals("ink.blank.tiny_canvas", h.state.copyKey)
        assertEquals("ink.blank.tiny_canvas.hint", h.state.hintKey)
    }

    @Test
    fun `priority picks zero particles over strength and canvas`() {
        val h = InkblankHost()
        h.dispatch(InkblankEvent.Assess(particleCount = 0, strength = 0, width = 3, height = 3))
        assertEquals(InkblankReason.ZERO_PARTICLES, h.state.reason)
    }

    @Test
    fun `priority picks zero strength over tiny canvas`() {
        val h = InkblankHost()
        h.dispatch(InkblankEvent.Assess(particleCount = 8, strength = 0, width = 3, height = 3))
        assertEquals(InkblankReason.ZERO_STRENGTH, h.state.reason)
    }

    @Test
    fun `negative particle count fails host`() {
        val h = InkblankHost()
        h.dispatch(InkblankEvent.Assess(particleCount = -1, strength = 100, width = 200, height = 200))
        assertEquals(InkblankStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative width fails host`() {
        val h = InkblankHost()
        h.dispatch(InkblankEvent.Assess(particleCount = 4, strength = 100, width = -2, height = 200))
        assertEquals(InkblankStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `identical repeat assess is idempotent`() {
        val h = InkblankHost()
        h.dispatch(InkblankEvent.Assess(particleCount = 6, strength = 200, width = 300, height = 200))
        h.dispatch(InkblankEvent.Assess(particleCount = 6, strength = 200, width = 300, height = 200))
        assertEquals(InkblankMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `fallback count rises on each blank reason`() {
        val h = InkblankHost()
        h.dispatch(InkblankEvent.Assess(particleCount = 0, strength = 100, width = 200, height = 200))
        h.dispatch(InkblankEvent.Assess(particleCount = 4, strength = 0, width = 200, height = 200))
        assertEquals(2, h.stats.fallbackCount)
    }

    @Test
    fun `reset returns to empty and clears assessment`() {
        val h = InkblankHost()
        h.dispatch(InkblankEvent.Assess(particleCount = 0, strength = 100, width = 200, height = 200))
        h.dispatch(InkblankEvent.Reset)
        assertEquals(InkblankStage.Empty, h.stage)
        assertEquals("ink.blank.none", h.state.copyKey)
        assertEquals(0, h.state.canvasArea)
    }

    @Test
    fun `failed host rejects later assess`() {
        val h = InkblankHost()
        h.dispatch(InkblankEvent.Assess(particleCount = -1, strength = 100, width = 200, height = 200))
        h.dispatch(InkblankEvent.Assess(particleCount = 4, strength = 100, width = 200, height = 200))
        assertEquals(InkblankStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `failed reason names assessment parameter`() {
        val h = InkblankHost()
        h.dispatch(InkblankEvent.Assess(particleCount = -1, strength = 100, width = 200, height = 200))
        assertTrue(h.reason.contains("评估参数"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkblankHost()
        h.dispatch(InkblankEvent.Assess(particleCount = -1, strength = 100, width = 200, height = 200))
        h.dispatch(InkblankEvent.Reset)
        assertEquals(InkblankStage.Empty, h.stage)
        assertEquals("", h.reason)
        assertEquals(InkblankMark.PLAIN, h.lastMark)
    }

    @Test
    fun `canvas area exactly one hundred is not tiny`() {
        val h = InkblankHost()
        h.dispatch(InkblankEvent.Assess(particleCount = 8, strength = 300, width = 10, height = 10))
        assertEquals(100, h.state.canvasArea)
        assertEquals(InkblankReason.NONE, h.state.reason)
        assertEquals(InkblankStage.Ready, h.stage)
    }
}
