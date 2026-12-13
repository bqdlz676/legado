package io.legado.app.core.host.shelfdivider

import io.legado.app.core.host.shelfdivider.DividerSpec
import io.legado.app.core.host.shelfdivider.ShelfdividerEvent
import io.legado.app.core.host.shelfdivider.ShelfdividerHost
import io.legado.app.core.host.shelfdivider.ShelfdividerRole
import io.legado.app.core.host.shelfdivider.ShelfdividerStage
import io.legado.app.core.host.shelfdivider.ShelfdividerStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架隔板状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfdividerHostTest {

    private fun host(): ShelfdividerHost = ShelfdividerHost()

    private fun spec(afterIndex: Int, thickness: Float): DividerSpec =
        DividerSpec(afterIndex = afterIndex, thicknessDp = thickness)

    @Test
    fun `single group rejected`() {
        val h = host()
        h.dispatch(ShelfdividerEvent.DataReady(listOf(spec(0, 6f))))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfdividerRole.REJECTED, h.lastMark)
        assertTrue(h.state.specs.isEmpty())
        assertEquals(ShelfdividerStage.Empty, h.stage)
    }

    @Test
    fun `empty groups rejected`() {
        val h = host()
        h.dispatch(ShelfdividerEvent.DataReady(emptyList()))
        assertEquals(1, h.stats.rejectedCount)
        assertTrue(h.state.specs.isEmpty())
    }

    @Test
    fun `out of range after index dropped`() {
        val h = host()
        h.dispatch(ShelfdividerEvent.DataReady(listOf(spec(0, 6f), spec(1, 6f), spec(3, 6f))))
        assertEquals(1, h.stats.droppedCount)
        assertEquals(2, h.state.specs.size)
        assertEquals(ShelfdividerRole.DROPPED, h.lastMark)
    }

    @Test
    fun `negative after index dropped`() {
        val h = host()
        h.dispatch(ShelfdividerEvent.DataReady(listOf(spec(-1, 6f), spec(0, 6f))))
        assertEquals(1, h.stats.droppedCount)
        assertEquals(1, h.state.specs.size)
        assertEquals(0, h.state.specs.first().afterIndex)
    }

    @Test
    fun `thickness below minimum clamped`() {
        val h = host()
        h.dispatch(ShelfdividerEvent.DataReady(listOf(spec(0, 1f), spec(1, 6f))))
        assertEquals(2f, h.state.specs.first().thicknessDp, 0f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfdividerRole.CLAMPED, h.lastMark)
    }

    @Test
    fun `thickness above maximum clamped`() {
        val h = host()
        h.dispatch(ShelfdividerEvent.DataReady(listOf(spec(0, 20f), spec(1, 6f))))
        assertEquals(12f, h.state.specs.first().thicknessDp, 0f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `duplicate after index keeps first`() {
        val h = host()
        h.dispatch(ShelfdividerEvent.DataReady(listOf(spec(0, 6f), spec(0, 9f), spec(1, 6f))))
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(2, h.state.specs.size)
        assertEquals(6f, h.state.specs.first().thicknessDp, 0f)
        assertEquals(ShelfdividerRole.DEDUPED, h.lastMark)
    }

    @Test
    fun `collapse halves thickness and counts thinned`() {
        val h = host()
        h.dispatch(ShelfdividerEvent.DataReady(listOf(spec(0, 6f), spec(1, 6f), spec(2, 6f))))
        h.dispatch(ShelfdividerEvent.SetCollapsed(true))
        assertEquals(3, h.stats.thinnedCount)
        assertTrue(h.state.collapsed)
        assertEquals(3f, h.state.specs.first().thicknessDp, 0f)
        assertEquals(ShelfdividerRole.THINNED, h.lastMark)
    }

    @Test
    fun `uncollapse restores thickness`() {
        val h = host()
        h.dispatch(ShelfdividerEvent.DataReady(listOf(spec(0, 6f), spec(1, 6f))))
        h.dispatch(ShelfdividerEvent.SetCollapsed(true))
        h.dispatch(ShelfdividerEvent.SetCollapsed(false))
        assertFalse(h.state.collapsed)
        assertEquals(6f, h.state.specs.first().thicknessDp, 0f)
    }

    @Test
    fun `reset clears dividers`() {
        val h = host()
        h.dispatch(ShelfdividerEvent.DataReady(listOf(spec(0, 6f), spec(1, 6f))))
        h.dispatch(ShelfdividerEvent.Reset)
        assertEquals(ShelfdividerStage.Empty, h.stage)
        assertTrue(h.state.specs.isEmpty())
        assertFalse(h.state.collapsed)
    }

    @Test
    fun `degraded after dropped`() {
        val h = host()
        h.dispatch(ShelfdividerEvent.DataReady(listOf(spec(0, 6f), spec(3, 6f))))
        assertEquals(ShelfdividerStage.Degraded, h.stage)
    }

    @Test
    fun `data ready replaces previous list`() {
        val h = host()
        h.dispatch(ShelfdividerEvent.DataReady(listOf(spec(0, 6f), spec(1, 6f), spec(2, 6f))))
        h.dispatch(ShelfdividerEvent.DataReady(listOf(spec(0, 6f), spec(1, 6f))))
        assertEquals(2, h.state.specs.size)
    }

    @Test
    fun `non finite thickness fails`() {
        val h = host()
        h.dispatch(ShelfdividerEvent.DataReady(listOf(spec(0, Float.NaN), spec(1, 6f))))
        assertEquals(ShelfdividerStage.Failed, h.stage)
        assertTrue(h.reason != null)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(ShelfdividerEvent.DataReady(listOf(spec(0, 6f), spec(0, 9f), spec(3, 6f))))
        h.dispatch(ShelfdividerEvent.SetCollapsed(true))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["dedupedCount"])
        assertEquals(1, snap["droppedCount"])
        val empty = ShelfdividerStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `repeat same group list keeps identical specs`() {
        val h = host()
        val groups = listOf(spec(0, 6f), spec(1, 6f), spec(2, 6f))
        h.dispatch(ShelfdividerEvent.DataReady(groups))
        val first = h.state.specs
        h.dispatch(ShelfdividerEvent.DataReady(groups))
        assertEquals(first, h.state.specs)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `collapse before data ready out of order stays collapsed and thins`() {
        // 乱序不崩：先折叠、再载入隔板，新载入隔板同口径减薄并保持折叠态。
        val h = host()
        h.dispatch(ShelfdividerEvent.SetCollapsed(true))
        h.dispatch(ShelfdividerEvent.DataReady(listOf(spec(0, 6f), spec(1, 6f))))
        assertTrue(h.state.collapsed)
        assertEquals(3f, h.state.specs.first().thicknessDp, 0f)
        assertEquals(2, h.stats.thinnedCount)
    }

    @Test
    fun `repeat same collapsed flag does not double thin`() {
        val h = host()
        h.dispatch(ShelfdividerEvent.DataReady(listOf(spec(0, 6f), spec(1, 6f))))
        h.dispatch(ShelfdividerEvent.SetCollapsed(true))
        val thinned = h.stats.thinnedCount
        // 幂等：同值再推不重复减薄，标记回落 PLAIN。
        h.dispatch(ShelfdividerEvent.SetCollapsed(true))
        assertEquals(thinned, h.stats.thinnedCount)
        assertEquals(ShelfdividerRole.PLAIN, h.lastMark)
    }

    @Test
    fun `reset after loaded sequence clears specs and keeps event total`() {
        val h = host()
        h.dispatch(ShelfdividerEvent.DataReady(listOf(spec(0, 6f), spec(1, 6f))))
        h.dispatch(ShelfdividerEvent.Reset)
        assertTrue(h.state.specs.isEmpty())
        assertFalse(h.state.collapsed)
        assertEquals(ShelfdividerStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
    }
}
