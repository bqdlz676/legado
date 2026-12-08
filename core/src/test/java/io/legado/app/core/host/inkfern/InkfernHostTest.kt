package io.legado.app.core.host.inkfern

import io.legado.app.core.host.inkfern.InkfernEvent
import io.legado.app.core.host.inkfern.InkfernHost
import io.legado.app.core.host.inkfern.InkfernMark
import io.legado.app.core.host.inkfern.InkfernStage
import io.legado.app.core.host.inkfern.InkfernStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨蕨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkfernHostTest {

    @Test
    fun `fresh host starts empty with zero spread`() {
        val h = InkfernHost()
        assertEquals(InkfernStage.Empty, h.stage)
        assertEquals(0f, h.state.spread, 0.0001f)
        assertFalse(h.state.curled)
    }

    @Test
    fun `moderate fronds and depth land ready with computed spread`() {
        val h = InkfernHost()
        h.dispatch(InkfernEvent.SetFronds(8))
        h.dispatch(InkfernEvent.SetDepth(0.5f))
        assertEquals(InkfernStage.Ready, h.stage)
        assertEquals(0.52f, h.state.spread, 0.0001f)
        assertFalse(h.state.curled)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `fronds above fifteen clamp to max`() {
        val h = InkfernHost()
        h.dispatch(InkfernEvent.SetFronds(20))
        assertEquals(15, h.state.spec.frondCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `fronds below three clamp to min`() {
        val h = InkfernHost()
        h.dispatch(InkfernEvent.SetFronds(0))
        assertEquals(3, h.state.spec.frondCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth above one clamps to max`() {
        val h = InkfernHost()
        h.dispatch(InkfernEvent.SetFronds(8))
        h.dispatch(InkfernEvent.SetDepth(1.5f))
        assertEquals(1f, h.state.spec.inkDepth, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth below zero clamps to min`() {
        val h = InkfernHost()
        h.dispatch(InkfernEvent.SetFronds(8))
        h.dispatch(InkfernEvent.SetDepth(-0.4f))
        assertEquals(0f, h.state.spec.inkDepth, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `sparse dark fern marks curled and degrades`() {
        val h = InkfernHost()
        h.dispatch(InkfernEvent.SetFronds(3))
        h.dispatch(InkfernEvent.SetDepth(1f))
        assertEquals(0.12f, h.state.spread, 0.0001f)
        assertTrue(h.state.curled)
        assertEquals(1, h.stats.curledCount)
        assertEquals(InkfernStage.Degraded, h.stage)
    }

    @Test
    fun `repeated fronds event is idempotent`() {
        val h = InkfernHost()
        h.dispatch(InkfernEvent.SetFronds(8))
        h.dispatch(InkfernEvent.SetDepth(0.5f))
        h.dispatch(InkfernEvent.SetFronds(8))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkfernMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated depth event is idempotent`() {
        val h = InkfernHost()
        h.dispatch(InkfernEvent.SetFronds(8))
        h.dispatch(InkfernEvent.SetDepth(0.5f))
        val before = h.stats.successCount
        h.dispatch(InkfernEvent.SetDepth(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkfernMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkfernHost()
        h.dispatch(InkfernEvent.SetFronds(8))
        h.dispatch(InkfernEvent.SetDepth(0.5f))
        h.dispatch(InkfernEvent.Reset)
        assertEquals(InkfernStage.Empty, h.stage)
        assertEquals(0f, h.state.spread, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkfernHost()
        h.dispatch(InkfernEvent.SetFronds(20))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkfernStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `set depth before fronds is rejected`() {
        val h = InkfernHost()
        h.dispatch(InkfernEvent.SetDepth(0.5f))
        assertEquals(InkfernStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkfernMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite depth lands failed and rejected`() {
        val h = InkfernHost()
        h.dispatch(InkfernEvent.SetFronds(8))
        h.dispatch(InkfernEvent.SetDepth(Float.NaN))
        assertEquals(InkfernStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        h.dispatch(InkfernEvent.SetDepth(0.5f))
        assertEquals(InkfernStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `lush fern is not curled`() {
        val h = InkfernHost()
        h.dispatch(InkfernEvent.SetFronds(8))
        h.dispatch(InkfernEvent.SetDepth(0.5f))
        assertEquals(0.52f, h.state.spread, 0.0001f)
        assertFalse(h.state.curled)
        assertEquals(0, h.stats.curledCount)
    }

    @Test
    fun `failed reason names depth field`() {
        val h = InkfernHost()
        h.dispatch(InkfernEvent.SetFronds(8))
        h.dispatch(InkfernEvent.SetDepth(Float.NaN))
        assertTrue(h.reason!!.contains("墨绿"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkfernHost()
        h.dispatch(InkfernEvent.SetFronds(8))
        h.dispatch(InkfernEvent.SetDepth(Float.POSITIVE_INFINITY))
        h.dispatch(InkfernEvent.Reset)
        assertEquals(InkfernStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkfernMark.PLAIN, h.lastMark)
    }
}
