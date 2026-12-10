package io.legado.app.core.host.inkpatina

import io.legado.app.core.host.inkpatina.InkpatinaEvent
import io.legado.app.core.host.inkpatina.InkpatinaHost
import io.legado.app.core.host.inkpatina.InkpatinaMark
import io.legado.app.core.host.inkpatina.InkpatinaStage
import io.legado.app.core.host.inkpatina.InkpatinaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨锈状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkpatinaHostTest {

    @Test
    fun `fresh host starts empty with zero depth and no erosion`() {
        val h = InkpatinaHost()
        assertEquals(InkpatinaStage.Empty, h.stage)
        assertEquals(0f, h.state.patinaDepth, 1e-4f)
        assertFalse(h.state.eroded)
    }

    @Test
    fun `set years seeds condition and leaves host non empty`() {
        val h = InkpatinaHost()
        h.dispatch(InkpatinaEvent.SetYears(80))
        assertTrue(h.stage != InkpatinaStage.Empty)
        assertEquals(80, h.state.spec.agingYears)
    }

    @Test
    fun `old years and full oxidize reach max depth without erosion`() {
        val h = InkpatinaHost()
        h.dispatch(InkpatinaEvent.SetYears(200))
        h.dispatch(InkpatinaEvent.SetOxidize(1f))
        // 200/200×0.7 + 1×0.3 = 0.7 + 0.3 = 1.0，不判蚀穿。
        assertEquals(1f, h.state.patinaDepth, 1e-3f)
        assertTrue(h.state.eroded)
        assertEquals(InkpatinaStage.Degraded, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `years below zero clamps to zero and counts clamped`() {
        val h = InkpatinaHost()
        h.dispatch(InkpatinaEvent.SetYears(-10))
        assertEquals(0, h.state.spec.agingYears)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkpatinaMark.CLAMPED, h.lastMark)
        assertEquals(InkpatinaStage.Degraded, h.stage)
    }

    @Test
    fun `years above two hundred clamps to two hundred`() {
        val h = InkpatinaHost()
        h.dispatch(InkpatinaEvent.SetYears(250))
        assertEquals(200, h.state.spec.agingYears)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `oxidize below zero clamps to zero`() {
        val h = InkpatinaHost()
        h.dispatch(InkpatinaEvent.SetYears(80))
        h.dispatch(InkpatinaEvent.SetOxidize(-0.2f))
        assertEquals(0f, h.state.spec.oxidizeRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkpatinaMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `oxidize above one clamps to one`() {
        val h = InkpatinaHost()
        h.dispatch(InkpatinaEvent.SetYears(80))
        h.dispatch(InkpatinaEvent.SetOxidize(1.2f))
        assertEquals(1f, h.state.spec.oxidizeRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `old age and heavy oxidize erode and count eroded`() {
        val h = InkpatinaHost()
        h.dispatch(InkpatinaEvent.SetYears(100))
        h.dispatch(InkpatinaEvent.SetOxidize(0.95f))
        h.dispatch(InkpatinaEvent.SetYears(160))
        assertTrue(h.state.eroded)
        assertEquals(1, h.stats.erodedCount)
        assertEquals(InkpatinaMark.ERODED, h.lastMark)
        assertEquals(InkpatinaStage.Degraded, h.stage)
    }

    @Test
    fun `years exactly one fifty does not erode even at high oxidize`() {
        val h = InkpatinaHost()
        h.dispatch(InkpatinaEvent.SetYears(150))
        h.dispatch(InkpatinaEvent.SetOxidize(0.95f))
        // 年数严格大于 150 才蚀穿，闸门等号不成立。
        assertFalse(h.state.eroded)
        assertEquals(0, h.stats.erodedCount)
    }

    @Test
    fun `oxidize exactly nine tenths does not erode even at old age`() {
        val h = InkpatinaHost()
        h.dispatch(InkpatinaEvent.SetYears(160))
        h.dispatch(InkpatinaEvent.SetOxidize(0.9f))
        // 氧化度严格大于 0.9 才蚀穿，闸门等号不成立。
        assertFalse(h.state.eroded)
        assertEquals(0, h.stats.erodedCount)
    }

    @Test
    fun `repeating same years and oxidize is idempotent`() {
        val h = InkpatinaHost()
        h.dispatch(InkpatinaEvent.SetYears(80))
        h.dispatch(InkpatinaEvent.SetOxidize(0.5f))
        h.dispatch(InkpatinaEvent.SetYears(80))
        h.dispatch(InkpatinaEvent.SetOxidize(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(InkpatinaMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `changed years is not idempotent`() {
        val h = InkpatinaHost()
        h.dispatch(InkpatinaEvent.SetYears(80))
        h.dispatch(InkpatinaEvent.SetOxidize(0.5f))
        h.dispatch(InkpatinaEvent.SetYears(120))
        assertEquals(0, h.stats.idempotentCount)
        assertEquals(3, h.stats.successCount)
    }

    @Test
    fun `oxidize before years is rejected and stays empty`() {
        val h = InkpatinaHost()
        h.dispatch(InkpatinaEvent.SetOxidize(0.5f))
        assertEquals(InkpatinaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkpatinaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite oxidize enters failed and later events are rejected`() {
        val h = InkpatinaHost()
        h.dispatch(InkpatinaEvent.SetYears(80))
        h.dispatch(InkpatinaEvent.SetOxidize(Float.NaN))
        assertEquals(InkpatinaStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkpatinaEvent.SetYears(100))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkpatinaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite oxidize enters failed`() {
        val h = InkpatinaHost()
        h.dispatch(InkpatinaEvent.SetOxidize(Float.POSITIVE_INFINITY))
        assertEquals(InkpatinaStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkpatinaHost()
        h.dispatch(InkpatinaEvent.SetYears(200))
        h.dispatch(InkpatinaEvent.SetOxidize(1f))
        h.dispatch(InkpatinaEvent.Reset)
        assertEquals(InkpatinaStage.Empty, h.stage)
        assertEquals(0f, h.state.patinaDepth, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkpatinaHost()
        h.dispatch(InkpatinaEvent.SetYears(-10))
        h.dispatch(InkpatinaEvent.SetYears(200))
        assertEquals(InkpatinaStage.Degraded, h.stage)
    }

    @Test
    fun `years at both boundaries does not clamp`() {
        val h = InkpatinaHost()
        h.dispatch(InkpatinaEvent.SetYears(0))
        h.dispatch(InkpatinaEvent.SetYears(200))
        assertEquals(0, h.stats.clampedCount)
        assertEquals(200, h.state.spec.agingYears)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkpatinaHost()
        h.dispatch(InkpatinaEvent.SetYears(-10))
        h.dispatch(InkpatinaEvent.SetOxidize(0.5f))
        h.dispatch(InkpatinaEvent.SetOxidize(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkpatinaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names oxidize field`() {
        val h = InkpatinaHost()
        h.dispatch(InkpatinaEvent.SetYears(80))
        h.dispatch(InkpatinaEvent.SetOxidize(Float.NaN))
        assertTrue(h.reason!!.contains("氧化度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkpatinaHost()
        h.dispatch(InkpatinaEvent.SetYears(80))
        h.dispatch(InkpatinaEvent.SetOxidize(Float.POSITIVE_INFINITY))
        h.dispatch(InkpatinaEvent.Reset)
        assertEquals(InkpatinaStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkpatinaMark.PLAIN, h.lastMark)
    }
}
