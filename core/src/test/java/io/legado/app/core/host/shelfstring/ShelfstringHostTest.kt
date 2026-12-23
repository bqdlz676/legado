package io.legado.app.core.host.shelfstring

import io.legado.app.core.host.shelfstring.ShelfstringEvent
import io.legado.app.core.host.shelfstring.ShelfstringHost
import io.legado.app.core.host.shelfstring.ShelfstringMark
import io.legado.app.core.host.shelfstring.ShelfstringStage
import io.legado.app.core.host.shelfstring.ShelfstringStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 拉线状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfstringHostTest {

    @Test
    fun `fresh host starts empty with zero anti sway and no slack`() {
        val h = ShelfstringHost()
        assertEquals(ShelfstringStage.Empty, h.stage)
        assertEquals(0f, h.state.antiSway, 1e-4f)
        assertFalse(h.state.slack)
        assertEquals(0.5f, h.state.spec.wireDiameterMm, 1e-4f)
        assertEquals(0f, h.state.spec.tensionN, 1e-4f)
    }

    @Test
    fun `set diameter seeds condition and lands ready`() {
        val h = ShelfstringHost()
        h.dispatch(ShelfstringEvent.SetDiameter(2f))
        assertEquals(ShelfstringStage.Ready, h.stage)
        assertEquals(2f, h.state.spec.wireDiameterMm, 1e-4f)
        assertEquals(0.2f, h.state.antiSway, 1e-4f)
    }

    @Test
    fun `diameter out of range clamps to bounds`() {
        val h = ShelfstringHost()
        h.dispatch(ShelfstringEvent.SetDiameter(0.2f))
        assertEquals(0.5f, h.state.spec.wireDiameterMm, 1e-4f)
        h.dispatch(ShelfstringEvent.SetDiameter(5f))
        assertEquals(4f, h.state.spec.wireDiameterMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfstringMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `tension out of range clamps to bounds`() {
        val h = ShelfstringHost()
        h.dispatch(ShelfstringEvent.SetDiameter(2f))
        h.dispatch(ShelfstringEvent.SetTension(-10f))
        assertEquals(0f, h.state.spec.tensionN, 1e-4f)
        h.dispatch(ShelfstringEvent.SetTension(250f))
        assertEquals(200f, h.state.spec.tensionN, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `low tension flags slack and counts it`() {
        val h = ShelfstringHost()
        h.dispatch(ShelfstringEvent.SetDiameter(2f))
        h.dispatch(ShelfstringEvent.SetTension(29f))
        assertEquals(0.287f, h.state.antiSway, 1e-4f)
        assertTrue(h.state.slack)
        assertEquals(1, h.stats.slackCount)
        assertEquals(ShelfstringMark.SLACK, h.lastMark)
        assertEquals(ShelfstringStage.Degraded, h.stage)
    }

    @Test
    fun `set tension before diameter set is rejected and stays empty`() {
        val h = ShelfstringHost()
        h.dispatch(ShelfstringEvent.SetTension(50f))
        assertEquals(ShelfstringStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfstringMark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.tensionN, 1e-4f)
    }

    @Test
    fun `repeating same diameter and tension is idempotent and keeps state`() {
        val h = ShelfstringHost()
        h.dispatch(ShelfstringEvent.SetDiameter(2f))
        h.dispatch(ShelfstringEvent.SetTension(100f))
        h.dispatch(ShelfstringEvent.SetDiameter(2f))
        h.dispatch(ShelfstringEvent.SetTension(100f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfstringMark.IDEMPOTENT, h.lastMark)
        assertEquals(100f, h.state.spec.tensionN, 1e-4f)
    }

    @Test
    fun `resubmitting a clamped diameter still counts clamped not idempotent`() {
        val h = ShelfstringHost()
        h.dispatch(ShelfstringEvent.SetDiameter(0.2f))
        h.dispatch(ShelfstringEvent.SetDiameter(0.2f))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `tension at exactly thirty does not slack`() {
        val h = ShelfstringHost()
        h.dispatch(ShelfstringEvent.SetDiameter(2f))
        h.dispatch(ShelfstringEvent.SetTension(30f))
        assertEquals(0.29f, h.state.antiSway, 1e-4f)
        assertFalse(h.state.slack)
        assertEquals(0, h.stats.slackCount)
    }

    @Test
    fun `anti sway blends diameter and tension terms`() {
        val h = ShelfstringHost()
        h.dispatch(ShelfstringEvent.SetDiameter(2f))
        h.dispatch(ShelfstringEvent.SetTension(100f))
        assertEquals(0.5f, h.state.antiSway, 1e-4f)
    }

    @Test
    fun `max terms reach full anti sway`() {
        val h = ShelfstringHost()
        h.dispatch(ShelfstringEvent.SetDiameter(4f))
        h.dispatch(ShelfstringEvent.SetTension(200f))
        assertEquals(1f, h.state.antiSway, 1e-4f)
        assertFalse(h.state.slack)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfstringHost()
        h.dispatch(ShelfstringEvent.SetDiameter(2f))
        h.dispatch(ShelfstringEvent.SetTension(29f))
        h.dispatch(ShelfstringEvent.Reset)
        assertEquals(ShelfstringStage.Empty, h.stage)
        assertFalse(h.state.slack)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite tension enters failed and later events are rejected`() {
        val h = ShelfstringHost()
        h.dispatch(ShelfstringEvent.SetDiameter(2f))
        h.dispatch(ShelfstringEvent.SetTension(Float.NaN))
        assertEquals(ShelfstringStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfstringEvent.SetDiameter(10f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfstringMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset can escape from failed back to empty`() {
        val h = ShelfstringHost()
        h.dispatch(ShelfstringEvent.SetDiameter(2f))
        h.dispatch(ShelfstringEvent.SetTension(Float.POSITIVE_INFINITY))
        assertEquals(ShelfstringStage.Failed, h.stage)
        h.dispatch(ShelfstringEvent.Reset)
        assertEquals(ShelfstringStage.Empty, h.stage)
        assertTrue(h.reason == null)
    }

    @Test
    fun `negative diameter clamps to lower bound without negative sway`() {
        val h = ShelfstringHost()
        h.dispatch(ShelfstringEvent.SetDiameter(-1f))
        assertEquals(0.5f, h.state.spec.wireDiameterMm, 1e-4f)
        assertEquals(0.05f, h.state.antiSway, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfstringHost()
        h.dispatch(ShelfstringEvent.SetDiameter(0.2f))
        h.dispatch(ShelfstringEvent.SetDiameter(0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = ShelfstringStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
