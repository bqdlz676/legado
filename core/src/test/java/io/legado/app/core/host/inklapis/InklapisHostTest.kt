package io.legado.app.core.host.inklapis

import io.legado.app.core.host.inklapis.InklapisEvent
import io.legado.app.core.host.inklapis.InklapisHost
import io.legado.app.core.host.inklapis.InklapisMark
import io.legado.app.core.host.inklapis.InklapisStage
import io.legado.app.core.host.inklapis.InklapisStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 青金墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InklapisHostTest {

    @Test
    fun `fresh host starts empty with zero sparkle and no settle`() {
        val h = InklapisHost()
        assertEquals(InklapisStage.Empty, h.stage)
        assertEquals(0f, h.state.sparkle, 1e-4f)
        assertFalse(h.state.settled)
    }

    @Test
    fun `set particle seeds condition and leaves host non empty`() {
        val h = InklapisHost()
        h.dispatch(InklapisEvent.SetParticle(30f))
        assertTrue(h.stage != InklapisStage.Empty)
        assertEquals(30f, h.state.spec.particleMicron, 1e-4f)
    }

    @Test
    fun `finest particle and full binder reach full sparkle without settle`() {
        val h = InklapisHost()
        h.dispatch(InklapisEvent.SetParticle(0.5f))
        h.dispatch(InklapisEvent.SetBinder(1f))
        // (60-0.5)/59.5×0.6 + 1×0.4 = 0.6 + 0.4 = 1.0，胶量 1.0 不沉底。
        assertEquals(1f, h.state.sparkle, 1e-4f)
        assertFalse(h.state.settled)
        assertEquals(InklapisStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `coarsest particle and zero binder yield zero sparkle and settle`() {
        val h = InklapisHost()
        h.dispatch(InklapisEvent.SetParticle(60f))
        h.dispatch(InklapisEvent.SetBinder(0f))
        // (60-60)/59.5×0.6 + 0×0.4 = 0，胶量 0 < 0.2 判沉底。
        assertEquals(0f, h.state.sparkle, 1e-4f)
        assertTrue(h.state.settled)
        assertEquals(1, h.stats.settledCount)
        assertEquals(InklapisStage.Degraded, h.stage)
    }

    @Test
    fun `sparkle blends particle and binder parts`() {
        val h = InklapisHost()
        h.dispatch(InklapisEvent.SetParticle(30f))
        h.dispatch(InklapisEvent.SetBinder(0.5f))
        // (60-30)/59.5×0.6 + 0.5×0.4 ≈ 0.3025 + 0.2 = 0.5025。
        assertEquals(0.5025f, h.state.sparkle, 1e-3f)
        assertFalse(h.state.settled)
    }

    @Test
    fun `binder exactly two tenths does not settle`() {
        val h = InklapisHost()
        h.dispatch(InklapisEvent.SetParticle(30f))
        h.dispatch(InklapisEvent.SetBinder(0.2f))
        // 严格小于 0.2 才沉底：0.2 < 0.2 不成立。
        assertFalse(h.state.settled)
        assertEquals(0, h.stats.settledCount)
    }

    @Test
    fun `binder below two tenths is flagged settled`() {
        val h = InklapisHost()
        h.dispatch(InklapisEvent.SetParticle(30f))
        h.dispatch(InklapisEvent.SetBinder(0.19f))
        assertTrue(h.state.settled)
        assertEquals(1, h.stats.settledCount)
        assertEquals(InklapisMark.SETTLED, h.lastMark)
        assertEquals(InklapisStage.Degraded, h.stage)
    }

    @Test
    fun `particle below half micron clamps to half and counts clamped`() {
        val h = InklapisHost()
        h.dispatch(InklapisEvent.SetParticle(0.1f))
        assertEquals(0.5f, h.state.spec.particleMicron, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InklapisMark.CLAMPED, h.lastMark)
        assertEquals(InklapisStage.Degraded, h.stage)
    }

    @Test
    fun `particle above sixty clamps to sixty`() {
        val h = InklapisHost()
        h.dispatch(InklapisEvent.SetParticle(100f))
        assertEquals(60f, h.state.spec.particleMicron, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `binder below zero clamps to zero`() {
        val h = InklapisHost()
        h.dispatch(InklapisEvent.SetParticle(30f))
        h.dispatch(InklapisEvent.SetBinder(-0.3f))
        assertEquals(0f, h.state.spec.binderRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `binder above one clamps to one`() {
        val h = InklapisHost()
        h.dispatch(InklapisEvent.SetParticle(30f))
        h.dispatch(InklapisEvent.SetBinder(1.5f))
        assertEquals(1f, h.state.spec.binderRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same particle and binder is idempotent`() {
        val h = InklapisHost()
        h.dispatch(InklapisEvent.SetParticle(30f))
        h.dispatch(InklapisEvent.SetBinder(0.5f))
        h.dispatch(InklapisEvent.SetParticle(30f))
        h.dispatch(InklapisEvent.SetBinder(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InklapisMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5025f, h.state.sparkle, 1e-3f)
    }

    @Test
    fun `binder before particle is rejected and stays empty`() {
        val h = InklapisHost()
        h.dispatch(InklapisEvent.SetBinder(0.5f))
        assertEquals(InklapisStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InklapisMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite particle enters failed and later events are rejected`() {
        val h = InklapisHost()
        h.dispatch(InklapisEvent.SetParticle(30f))
        h.dispatch(InklapisEvent.SetParticle(Float.NaN))
        assertEquals(InklapisStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InklapisEvent.SetParticle(60f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InklapisMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite particle enters failed`() {
        val h = InklapisHost()
        h.dispatch(InklapisEvent.SetParticle(Float.POSITIVE_INFINITY))
        assertEquals(InklapisStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InklapisHost()
        h.dispatch(InklapisEvent.SetParticle(0.5f))
        h.dispatch(InklapisEvent.SetBinder(1f))
        h.dispatch(InklapisEvent.Reset)
        assertEquals(InklapisStage.Empty, h.stage)
        assertEquals(0f, h.state.sparkle, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InklapisHost()
        h.dispatch(InklapisEvent.SetParticle(100f))
        h.dispatch(InklapisEvent.SetParticle(30f))
        assertEquals(InklapisStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InklapisHost()
        h.dispatch(InklapisEvent.SetParticle(100f))
        h.dispatch(InklapisEvent.SetBinder(0.5f))
        h.dispatch(InklapisEvent.SetBinder(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InklapisStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names particle field`() {
        val h = InklapisHost()
        h.dispatch(InklapisEvent.SetParticle(Float.NaN))
        assertTrue(h.reason!!.contains("粒径"))
    }

    @Test
    fun `failed reason names binder field`() {
        val h = InklapisHost()
        h.dispatch(InklapisEvent.SetParticle(30f))
        h.dispatch(InklapisEvent.SetBinder(Float.NaN))
        assertEquals(InklapisStage.Failed, h.stage)
        assertTrue(h.reason!!.contains("胶量"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InklapisHost()
        h.dispatch(InklapisEvent.SetParticle(Float.POSITIVE_INFINITY))
        h.dispatch(InklapisEvent.Reset)
        assertEquals(InklapisStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InklapisMark.PLAIN, h.lastMark)
    }
}
