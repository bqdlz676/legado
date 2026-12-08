package io.legado.app.core.host.inksapgreen

import io.legado.app.core.host.inksapgreen.InksapgreenEvent
import io.legado.app.core.host.inksapgreen.InksapgreenHost
import io.legado.app.core.host.inksapgreen.InksapgreenMark
import io.legado.app.core.host.inksapgreen.InksapgreenStage
import io.legado.app.core.host.inksapgreen.InksapgreenStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 树汁绿墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InksapgreenHostTest {

    @Test
    fun `fresh host starts empty with zero verdancy and no fade`() {
        val h = InksapgreenHost()
        assertEquals(InksapgreenStage.Empty, h.stage)
        assertEquals(0f, h.state.verdancy, 1e-4f)
        assertFalse(h.state.faded)
    }

    @Test
    fun `set juice seeds condition and leaves host non empty`() {
        val h = InksapgreenHost()
        h.dispatch(InksapgreenEvent.SetJuice(0.6f))
        assertTrue(h.stage != InksapgreenStage.Empty)
        assertEquals(0.6f, h.state.spec.juiceRatio, 1e-4f)
    }

    @Test
    fun `full juice and half alum land ready without fade`() {
        val h = InksapgreenHost()
        h.dispatch(InksapgreenEvent.SetJuice(1f))
        h.dispatch(InksapgreenEvent.SetAlum(0.5f))
        // 1×0.7 + 0.5/0.5×0.3 = 0.7 + 0.3 = 1.0，不褪色。
        assertEquals(1.0f, h.state.verdancy, 1e-4f)
        assertFalse(h.state.faded)
        assertEquals(InksapgreenStage.Ready, h.stage)
    }

    @Test
    fun `verdancy blends juice and alum parts`() {
        val h = InksapgreenHost()
        h.dispatch(InksapgreenEvent.SetJuice(0.5f))
        h.dispatch(InksapgreenEvent.SetAlum(0.25f))
        // 0.5×0.7 + 0.25/0.5×0.3 = 0.35 + 0.15 = 0.5。
        assertEquals(0.5f, h.state.verdancy, 1e-4f)
    }

    @Test
    fun `juice below zero clamps to zero and counts clamped`() {
        val h = InksapgreenHost()
        h.dispatch(InksapgreenEvent.SetJuice(-0.3f))
        assertEquals(0f, h.state.spec.juiceRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InksapgreenMark.CLAMPED, h.lastMark)
        assertEquals(InksapgreenStage.Degraded, h.stage)
    }

    @Test
    fun `juice above one clamps to one`() {
        val h = InksapgreenHost()
        h.dispatch(InksapgreenEvent.SetJuice(1.3f))
        assertEquals(1f, h.state.spec.juiceRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `alum below zero clamps to zero`() {
        val h = InksapgreenHost()
        h.dispatch(InksapgreenEvent.SetJuice(1f))
        h.dispatch(InksapgreenEvent.SetAlum(-0.2f))
        assertEquals(0f, h.state.spec.alumRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InksapgreenMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `alum above half clamps to half`() {
        val h = InksapgreenHost()
        h.dispatch(InksapgreenEvent.SetJuice(1f))
        h.dispatch(InksapgreenEvent.SetAlum(0.8f))
        assertEquals(0.5f, h.state.spec.alumRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `alum under ten hundredths is flagged faded`() {
        val h = InksapgreenHost()
        h.dispatch(InksapgreenEvent.SetJuice(1f))
        h.dispatch(InksapgreenEvent.SetAlum(0.05f))
        // 0.7 + 0.05/0.5×0.3 = 0.7 + 0.03 = 0.73。
        assertTrue(h.state.faded)
        assertEquals(1, h.stats.fadedCount)
        assertEquals(InksapgreenMark.FADED, h.lastMark)
        assertEquals(InksapgreenStage.Degraded, h.stage)
    }

    @Test
    fun `alum exactly ten hundredths does not fade`() {
        val h = InksapgreenHost()
        h.dispatch(InksapgreenEvent.SetJuice(1f))
        h.dispatch(InksapgreenEvent.SetAlum(0.1f))
        // 0.7 + 0.1/0.5×0.3 = 0.7 + 0.06 = 0.76，严格小于才判褪色。
        assertEquals(0.76f, h.state.verdancy, 1e-4f)
        assertFalse(h.state.faded)
        assertEquals(0, h.stats.fadedCount)
    }

    @Test
    fun `repeating same juice and alum is idempotent`() {
        val h = InksapgreenHost()
        h.dispatch(InksapgreenEvent.SetJuice(0.5f))
        h.dispatch(InksapgreenEvent.SetAlum(0.25f))
        h.dispatch(InksapgreenEvent.SetJuice(0.5f))
        h.dispatch(InksapgreenEvent.SetAlum(0.25f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InksapgreenMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.verdancy, 1e-4f)
    }

    @Test
    fun `alum before juice is rejected and stays empty`() {
        val h = InksapgreenHost()
        h.dispatch(InksapgreenEvent.SetAlum(0.25f))
        assertEquals(InksapgreenStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InksapgreenMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite juice enters failed and later events are rejected`() {
        val h = InksapgreenHost()
        h.dispatch(InksapgreenEvent.SetJuice(Float.NaN))
        assertEquals(InksapgreenStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InksapgreenEvent.SetJuice(1f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InksapgreenMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite alum enters failed`() {
        val h = InksapgreenHost()
        h.dispatch(InksapgreenEvent.SetJuice(1f))
        h.dispatch(InksapgreenEvent.SetAlum(Float.POSITIVE_INFINITY))
        assertEquals(InksapgreenStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InksapgreenHost()
        h.dispatch(InksapgreenEvent.SetJuice(1f))
        h.dispatch(InksapgreenEvent.SetAlum(0.5f))
        h.dispatch(InksapgreenEvent.Reset)
        assertEquals(InksapgreenStage.Empty, h.stage)
        assertEquals(0f, h.state.verdancy, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InksapgreenHost()
        h.dispatch(InksapgreenEvent.SetJuice(1.3f))
        h.dispatch(InksapgreenEvent.SetJuice(0.5f))
        assertEquals(InksapgreenStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InksapgreenHost()
        h.dispatch(InksapgreenEvent.SetJuice(1.3f))
        h.dispatch(InksapgreenEvent.SetAlum(0.05f))
        h.dispatch(InksapgreenEvent.SetAlum(0.05f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["fadedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InksapgreenStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names juice field`() {
        val h = InksapgreenHost()
        h.dispatch(InksapgreenEvent.SetJuice(Float.NaN))
        assertTrue(h.reason!!.contains("树汁"))
    }

    @Test
    fun `failed reason names alum field`() {
        val h = InksapgreenHost()
        h.dispatch(InksapgreenEvent.SetJuice(1f))
        h.dispatch(InksapgreenEvent.SetAlum(Float.NaN))
        assertTrue(h.reason!!.contains("明矾"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InksapgreenHost()
        h.dispatch(InksapgreenEvent.SetJuice(Float.POSITIVE_INFINITY))
        h.dispatch(InksapgreenEvent.Reset)
        assertEquals(InksapgreenStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InksapgreenMark.PLAIN, h.lastMark)
    }
}
