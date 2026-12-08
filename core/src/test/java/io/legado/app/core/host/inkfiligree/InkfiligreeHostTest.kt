package io.legado.app.core.host.inkfiligree

import io.legado.app.core.host.inkfiligree.InkfiligreeEvent
import io.legado.app.core.host.inkfiligree.InkfiligreeHost
import io.legado.app.core.host.inkfiligree.InkfiligreeMark
import io.legado.app.core.host.inkfiligree.InkfiligreeStage
import io.legado.app.core.host.inkfiligree.InkfiligreeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨镂状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkfiligreeHostTest {

    @Test
    fun `fresh host starts empty with zero intricacy and no fracture`() {
        val h = InkfiligreeHost()
        assertEquals(InkfiligreeStage.Empty, h.stage)
        assertEquals(0f, h.state.intricacy, 1e-4f)
        assertFalse(h.state.fractured)
    }

    @Test
    fun `set openwork seeds condition and leaves host non empty`() {
        val h = InkfiligreeHost()
        h.dispatch(InkfiligreeEvent.SetOpenwork(20))
        assertTrue(h.stage != InkfiligreeStage.Empty)
        assertEquals(20, h.state.spec.openworkCount)
    }

    @Test
    fun `full openwork and full fineness reach full intricacy without fracture`() {
        val h = InkfiligreeHost()
        h.dispatch(InkfiligreeEvent.SetOpenwork(40))
        h.dispatch(InkfiligreeEvent.SetFineness(1f))
        // 40/40×0.5 + 1×0.5 = 0.5 + 0.5 = 1.0，不判破碎。
        assertEquals(1f, h.state.intricacy, 1e-4f)
        assertFalse(h.state.fractured)
        assertEquals(InkfiligreeStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `minimum openwork and zero fineness yield low intricacy and fracture`() {
        val h = InkfiligreeHost()
        h.dispatch(InkfiligreeEvent.SetOpenwork(4))
        h.dispatch(InkfiligreeEvent.SetFineness(0f))
        // 4/40×0.5 + 0×0.5 = 0.05，细度 0 < 0.15 判破碎。
        assertEquals(0.05f, h.state.intricacy, 1e-4f)
        assertTrue(h.state.fractured)
        assertEquals(1, h.stats.fracturedCount)
        assertEquals(InkfiligreeMark.FRACTURED, h.lastMark)
        assertEquals(InkfiligreeStage.Degraded, h.stage)
    }

    @Test
    fun `fineness exactly fifteen hundredths does not fracture`() {
        val h = InkfiligreeHost()
        h.dispatch(InkfiligreeEvent.SetOpenwork(40))
        h.dispatch(InkfiligreeEvent.SetFineness(0.15f))
        // 0.5 + 0.15×0.5 = 0.575，严格小于 0.15 才破碎，闸门等号不成立。
        assertEquals(0.575f, h.state.intricacy, 1e-3f)
        assertFalse(h.state.fractured)
    }

    @Test
    fun `fineness just below fifteen hundredths fractures`() {
        val h = InkfiligreeHost()
        h.dispatch(InkfiligreeEvent.SetOpenwork(40))
        h.dispatch(InkfiligreeEvent.SetFineness(0.14f))
        // 0.5 + 0.14×0.5 = 0.57，低于 0.15 判破碎。
        assertEquals(0.57f, h.state.intricacy, 1e-3f)
        assertTrue(h.state.fractured)
        assertEquals(1, h.stats.fracturedCount)
    }

    @Test
    fun `openwork below four clamps to four`() {
        val h = InkfiligreeHost()
        h.dispatch(InkfiligreeEvent.SetOpenwork(2))
        assertEquals(4, h.state.spec.openworkCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkfiligreeMark.CLAMPED, h.lastMark)
        assertEquals(InkfiligreeStage.Degraded, h.stage)
    }

    @Test
    fun `openwork above forty clamps to forty`() {
        val h = InkfiligreeHost()
        h.dispatch(InkfiligreeEvent.SetOpenwork(60))
        assertEquals(40, h.state.spec.openworkCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `fineness below zero clamps to zero`() {
        val h = InkfiligreeHost()
        h.dispatch(InkfiligreeEvent.SetOpenwork(20))
        h.dispatch(InkfiligreeEvent.SetFineness(-0.4f))
        assertEquals(0f, h.state.spec.inkThreadFineness, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkfiligreeMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `fineness above one clamps to one`() {
        val h = InkfiligreeHost()
        h.dispatch(InkfiligreeEvent.SetOpenwork(20))
        h.dispatch(InkfiligreeEvent.SetFineness(1.5f))
        assertEquals(1f, h.state.spec.inkThreadFineness, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same openwork and fineness is idempotent`() {
        val h = InkfiligreeHost()
        h.dispatch(InkfiligreeEvent.SetOpenwork(20))
        h.dispatch(InkfiligreeEvent.SetFineness(0.5f))
        h.dispatch(InkfiligreeEvent.SetOpenwork(20))
        h.dispatch(InkfiligreeEvent.SetFineness(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkfiligreeMark.IDEMPOTENT, h.lastMark)
        // 20/40×0.5 + 0.5×0.5 = 0.25 + 0.25 = 0.5。
        assertEquals(0.5f, h.state.intricacy, 1e-3f)
    }

    @Test
    fun `fineness before openwork is rejected and stays empty`() {
        val h = InkfiligreeHost()
        h.dispatch(InkfiligreeEvent.SetFineness(0.5f))
        assertEquals(InkfiligreeStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkfiligreeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite fineness enters failed and later events are rejected`() {
        val h = InkfiligreeHost()
        h.dispatch(InkfiligreeEvent.SetOpenwork(20))
        h.dispatch(InkfiligreeEvent.SetFineness(Float.NaN))
        assertEquals(InkfiligreeStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkfiligreeEvent.SetOpenwork(30))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkfiligreeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite fineness enters failed`() {
        val h = InkfiligreeHost()
        h.dispatch(InkfiligreeEvent.SetOpenwork(20))
        h.dispatch(InkfiligreeEvent.SetFineness(Float.POSITIVE_INFINITY))
        assertEquals(InkfiligreeStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkfiligreeHost()
        h.dispatch(InkfiligreeEvent.SetOpenwork(40))
        h.dispatch(InkfiligreeEvent.SetFineness(1f))
        h.dispatch(InkfiligreeEvent.Reset)
        assertEquals(InkfiligreeStage.Empty, h.stage)
        assertEquals(0f, h.state.intricacy, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkfiligreeHost()
        h.dispatch(InkfiligreeEvent.SetOpenwork(2))
        h.dispatch(InkfiligreeEvent.SetOpenwork(40))
        assertEquals(InkfiligreeStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkfiligreeHost()
        h.dispatch(InkfiligreeEvent.SetOpenwork(2))
        h.dispatch(InkfiligreeEvent.SetFineness(0.5f))
        h.dispatch(InkfiligreeEvent.SetFineness(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkfiligreeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names fineness field`() {
        val h = InkfiligreeHost()
        h.dispatch(InkfiligreeEvent.SetOpenwork(20))
        h.dispatch(InkfiligreeEvent.SetFineness(Float.NaN))
        assertTrue(h.reason!!.contains("墨丝"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkfiligreeHost()
        h.dispatch(InkfiligreeEvent.SetOpenwork(20))
        h.dispatch(InkfiligreeEvent.SetFineness(Float.POSITIVE_INFINITY))
        h.dispatch(InkfiligreeEvent.Reset)
        assertEquals(InkfiligreeStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkfiligreeMark.PLAIN, h.lastMark)
    }
}
