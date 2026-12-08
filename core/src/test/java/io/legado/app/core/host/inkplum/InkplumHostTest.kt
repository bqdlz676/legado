package io.legado.app.core.host.inkplum

import io.legado.app.core.host.inkplum.InkplumEvent
import io.legado.app.core.host.inkplum.InkplumHost
import io.legado.app.core.host.inkplum.InkplumMark
import io.legado.app.core.host.inkplum.InkplumStage
import io.legado.app.core.host.inkplum.InkplumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨梅状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkplumHostTest {

    @Test
    fun `fresh host starts empty with zero crispness and no clotting`() {
        val h = InkplumHost()
        assertEquals(InkplumStage.Empty, h.stage)
        assertEquals(0f, h.state.crispness, 1e-4f)
        assertFalse(h.state.clotted)
    }

    @Test
    fun `set zigzag seeds condition and leaves host non empty`() {
        val h = InkplumHost()
        h.dispatch(InkplumEvent.SetZigzag(12))
        assertTrue(h.stage != InkplumStage.Empty)
        assertEquals(12, h.state.spec.branchZigzag)
    }

    @Test
    fun `full zigzag and half scorch compute point seven five crispness without clotting`() {
        val h = InkplumHost()
        h.dispatch(InkplumEvent.SetZigzag(12))
        h.dispatch(InkplumEvent.SetScorch(0.5f))
        // 12/12×0.5 + (1−0.5)×0.5 = 0.5 + 0.25 = 0.75，不判板结。
        assertEquals(0.75f, h.state.crispness, 1e-4f)
        assertFalse(h.state.clotted)
        assertEquals(InkplumStage.Ready, h.stage)
    }

    @Test
    fun `sparse zigzag and heavy scorch yield low crispness and clotting`() {
        val h = InkplumHost()
        h.dispatch(InkplumEvent.SetZigzag(3))
        h.dispatch(InkplumEvent.SetScorch(1f))
        // 3/12×0.5 + 0×0.5 = 0.125，低于 0.3 判板结。
        assertEquals(0.125f, h.state.crispness, 1e-4f)
        assertTrue(h.state.clotted)
        assertEquals(1, h.stats.clottedCount)
        assertEquals(InkplumMark.CLOTTED, h.lastMark)
        assertEquals(InkplumStage.Degraded, h.stage)
    }

    @Test
    fun `crispness exactly point three does not clot but below does`() {
        val h = InkplumHost()
        h.dispatch(InkplumEvent.SetZigzag(3))
        h.dispatch(InkplumEvent.SetScorch(0.65f))
        // 0.125 + 0.35×0.5 = 0.3，严格小于才判板结。
        assertFalse(h.state.clotted)
        assertEquals(0.3f, h.state.crispness, 1e-4f)
        h.dispatch(InkplumEvent.SetScorch(0.66f))
        assertTrue(h.state.clotted)
        assertEquals(0.295f, h.state.crispness, 1e-4f)
    }

    @Test
    fun `zigzag below three clamps to three and counts clamped`() {
        val h = InkplumHost()
        h.dispatch(InkplumEvent.SetZigzag(0))
        assertEquals(3, h.state.spec.branchZigzag)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkplumMark.CLAMPED, h.lastMark)
        assertEquals(InkplumStage.Degraded, h.stage)
    }

    @Test
    fun `zigzag above twelve clamps to twelve`() {
        val h = InkplumHost()
        h.dispatch(InkplumEvent.SetZigzag(20))
        assertEquals(12, h.state.spec.branchZigzag)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `scorch below zero clamps to zero`() {
        val h = InkplumHost()
        h.dispatch(InkplumEvent.SetZigzag(12))
        h.dispatch(InkplumEvent.SetScorch(-0.2f))
        assertEquals(0f, h.state.spec.inkScorch, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkplumMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `scorch above one clamps to one`() {
        val h = InkplumHost()
        h.dispatch(InkplumEvent.SetZigzag(12))
        h.dispatch(InkplumEvent.SetScorch(1.5f))
        assertEquals(1f, h.state.spec.inkScorch, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same zigzag and scorch is idempotent`() {
        val h = InkplumHost()
        h.dispatch(InkplumEvent.SetZigzag(12))
        h.dispatch(InkplumEvent.SetScorch(0.5f))
        h.dispatch(InkplumEvent.SetZigzag(12))
        h.dispatch(InkplumEvent.SetScorch(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkplumMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.75f, h.state.crispness, 1e-4f)
    }

    @Test
    fun `scorch before zigzag is rejected and stays empty`() {
        val h = InkplumHost()
        h.dispatch(InkplumEvent.SetScorch(0.5f))
        assertEquals(InkplumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkplumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite scorch enters failed and later events are rejected`() {
        val h = InkplumHost()
        h.dispatch(InkplumEvent.SetZigzag(12))
        h.dispatch(InkplumEvent.SetScorch(Float.NaN))
        assertEquals(InkplumStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkplumEvent.SetScorch(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkplumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkplumHost()
        h.dispatch(InkplumEvent.SetZigzag(12))
        h.dispatch(InkplumEvent.SetScorch(0.5f))
        h.dispatch(InkplumEvent.Reset)
        assertEquals(InkplumStage.Empty, h.stage)
        assertEquals(0f, h.state.crispness, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkplumHost()
        h.dispatch(InkplumEvent.SetZigzag(0))
        h.dispatch(InkplumEvent.SetZigzag(0))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkplumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names scorch field`() {
        val h = InkplumHost()
        h.dispatch(InkplumEvent.SetZigzag(12))
        h.dispatch(InkplumEvent.SetScorch(Float.NaN))
        assertTrue(h.reason!!.contains("墨焦"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkplumHost()
        h.dispatch(InkplumEvent.SetZigzag(12))
        h.dispatch(InkplumEvent.SetScorch(Float.POSITIVE_INFINITY))
        h.dispatch(InkplumEvent.Reset)
        assertEquals(InkplumStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkplumMark.PLAIN, h.lastMark)
    }

    @Test
    fun `second zigzag dispatch does not double count clotted`() {
        val h = InkplumHost()
        h.dispatch(InkplumEvent.SetZigzag(3))
        h.dispatch(InkplumEvent.SetScorch(1f))
        assertEquals(1, h.stats.clottedCount)
        h.dispatch(InkplumEvent.SetZigzag(4))
        assertEquals(1, h.stats.clottedCount)
    }
}
