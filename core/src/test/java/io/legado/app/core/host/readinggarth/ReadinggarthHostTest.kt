package io.legado.app.core.host.readinggarth

import io.legado.app.core.host.readinggarth.GarthSpec
import io.legado.app.core.host.readinggarth.ReadinggarthEvent
import io.legado.app.core.host.readinggarth.ReadinggarthHost
import io.legado.app.core.host.readinggarth.ReadinggarthMark
import io.legado.app.core.host.readinggarth.ReadinggarthStage
import io.legado.app.core.host.readinggarth.ReadinggarthStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读庭院状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadinggarthHostTest {

    @Test
    fun `fresh host starts empty with zero calm and not exposed`() {
        val h = ReadinggarthHost()
        assertEquals(ReadinggarthStage.Empty, h.stage)
        assertEquals(0f, h.state.calm, 1e-4f)
        assertFalse(h.state.exposed)
    }

    @Test
    fun `set enclosure seeds condition and leaves host non empty`() {
        val h = ReadinggarthHost()
        h.dispatch(ReadinggarthEvent.SetEnclosure(0.5f))
        assertTrue(h.stage != ReadinggarthStage.Empty)
        assertEquals(0.5f, h.state.spec.enclosureRatio, 1e-4f)
    }

    @Test
    fun `fully enclosed shaded garth reaches full calm without exposed`() {
        val h = ReadinggarthHost()
        h.dispatch(ReadinggarthEvent.SetEnclosure(1f))
        h.dispatch(ReadinggarthEvent.SetCanopy(1f))
        // 1×0.6 + 1×0.4 = 1.0，不判暴露。
        assertEquals(1f, h.state.calm, 1e-4f)
        assertFalse(h.state.exposed)
        assertEquals(ReadinggarthStage.Ready, h.stage)
    }

    @Test
    fun `open bare garth yields low calm and exposes`() {
        val h = ReadinggarthHost()
        h.dispatch(ReadinggarthEvent.SetEnclosure(0f))
        h.dispatch(ReadinggarthEvent.SetCanopy(0f))
        // 0×0.6 + 0×0.4 = 0，低于 0.3 判暴露。
        assertEquals(0f, h.state.calm, 1e-4f)
        assertTrue(h.state.exposed)
        assertEquals(1, h.stats.exposedCount)
        assertEquals(ReadinggarthMark.EXPOSED, h.lastMark)
        assertEquals(ReadinggarthStage.Degraded, h.stage)
    }

    @Test
    fun `calm exactly three tenths stays sheltered while below it exposes`() {
        val h = ReadinggarthHost()
        h.dispatch(ReadinggarthEvent.SetEnclosure(0.5f))
        h.dispatch(ReadinggarthEvent.SetCanopy(0f))
        // 0.5×0.6 = 0.3，严格小于才判暴露，边界值不判。
        assertEquals(0.3f, h.state.calm, 1e-4f)
        assertFalse(h.state.exposed)
        h.dispatch(ReadinggarthEvent.SetEnclosure(0.4f))
        // 0.4×0.6 = 0.24，低于 0.3 判暴露。
        assertEquals(0.24f, h.state.calm, 1e-4f)
        assertTrue(h.state.exposed)
    }

    @Test
    fun `enclosure below zero clamps to zero and counts clamped`() {
        val h = ReadinggarthHost()
        h.dispatch(ReadinggarthEvent.SetEnclosure(-0.1f))
        assertEquals(0f, h.state.spec.enclosureRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadinggarthMark.CLAMPED, h.lastMark)
        assertEquals(ReadinggarthStage.Degraded, h.stage)
    }

    @Test
    fun `enclosure above one clamps to one`() {
        val h = ReadinggarthHost()
        h.dispatch(ReadinggarthEvent.SetEnclosure(1.2f))
        assertEquals(1f, h.state.spec.enclosureRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `canopy below zero clamps to zero`() {
        val h = ReadinggarthHost()
        h.dispatch(ReadinggarthEvent.SetEnclosure(0.5f))
        h.dispatch(ReadinggarthEvent.SetCanopy(-0.2f))
        assertEquals(0f, h.state.spec.canopyCover, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ReadinggarthMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `canopy above one clamps to one`() {
        val h = ReadinggarthHost()
        h.dispatch(ReadinggarthEvent.SetEnclosure(0.5f))
        h.dispatch(ReadinggarthEvent.SetCanopy(1.3f))
        assertEquals(1f, h.state.spec.canopyCover, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same enclosure and canopy is idempotent`() {
        val h = ReadinggarthHost()
        h.dispatch(ReadinggarthEvent.SetEnclosure(1f))
        h.dispatch(ReadinggarthEvent.SetCanopy(1f))
        h.dispatch(ReadinggarthEvent.SetEnclosure(1f))
        h.dispatch(ReadinggarthEvent.SetCanopy(1f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadinggarthMark.IDEMPOTENT, h.lastMark)
        assertEquals(1f, h.state.calm, 1e-4f)
    }

    @Test
    fun `canopy before enclosure is rejected and stays empty`() {
        val h = ReadinggarthHost()
        h.dispatch(ReadinggarthEvent.SetCanopy(0.5f))
        assertEquals(ReadinggarthStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadinggarthMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite enclosure enters failed and later events are rejected`() {
        val h = ReadinggarthHost()
        h.dispatch(ReadinggarthEvent.SetEnclosure(Float.NaN))
        assertEquals(ReadinggarthStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ReadinggarthEvent.SetCanopy(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadinggarthMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadinggarthHost()
        h.dispatch(ReadinggarthEvent.SetEnclosure(1f))
        h.dispatch(ReadinggarthEvent.SetCanopy(1f))
        h.dispatch(ReadinggarthEvent.Reset)
        assertEquals(ReadinggarthStage.Empty, h.stage)
        assertEquals(0f, h.state.calm, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadinggarthHost()
        h.dispatch(ReadinggarthEvent.SetEnclosure(-0.1f))
        h.dispatch(ReadinggarthEvent.SetEnclosure(-0.1f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadinggarthStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `initial spec exposes zero fields before any event`() {
        val h = ReadinggarthHost()
        val spec: GarthSpec = h.state.spec
        assertEquals(0f, spec.enclosureRatio, 1e-4f)
        assertEquals(0f, spec.canopyCover, 1e-4f)
    }

    @Test
    fun `infinite enclosure in either direction enters failed`() {
        val pos = ReadinggarthHost()
        pos.dispatch(ReadinggarthEvent.SetEnclosure(Float.POSITIVE_INFINITY))
        assertEquals(ReadinggarthStage.Failed, pos.stage)
        assertTrue(pos.reason != null)
        val neg = ReadinggarthHost()
        neg.dispatch(ReadinggarthEvent.SetEnclosure(Float.NEGATIVE_INFINITY))
        assertEquals(ReadinggarthStage.Failed, neg.stage)
        assertTrue(neg.reason != null)
    }
}
