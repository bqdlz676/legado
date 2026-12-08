package io.legado.app.core.host.inkbamboo

import io.legado.app.core.host.inkbamboo.InkbambooEvent
import io.legado.app.core.host.inkbamboo.InkbambooHost
import io.legado.app.core.host.inkbamboo.InkbambooMark
import io.legado.app.core.host.inkbamboo.InkbambooStage
import io.legado.app.core.host.inkbamboo.InkbambooStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 画中墨竹状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkbambooHostTest {

    @Test
    fun `fresh host starts empty with zero balance`() {
        val h = InkbambooHost()
        assertEquals(InkbambooStage.Empty, h.stage)
        assertEquals(0f, h.state.balance, 0.0001f)
        assertFalse(h.state.tooFull)
    }

    @Test
    fun `moderate node and tone land ready with computed balance`() {
        val h = InkbambooHost()
        h.dispatch(InkbambooEvent.DataReady(40))
        h.dispatch(InkbambooEvent.SetTone(0.5f))
        assertEquals(InkbambooStage.Ready, h.stage)
        assertEquals(0.5f, h.state.balance, 0.0001f)
        assertFalse(h.state.tooFull)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `node above one twenty clamps to max`() {
        val h = InkbambooHost()
        h.dispatch(InkbambooEvent.DataReady(150))
        assertEquals(120, h.state.spec.nodeCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `node below zero clamps to min`() {
        val h = InkbambooHost()
        h.dispatch(InkbambooEvent.DataReady(-8))
        assertEquals(0, h.state.spec.nodeCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tone above one clamps to max`() {
        val h = InkbambooHost()
        h.dispatch(InkbambooEvent.DataReady(40))
        h.dispatch(InkbambooEvent.SetTone(1.5f))
        assertEquals(1f, h.state.spec.inkTone, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `tone below zero clamps to min`() {
        val h = InkbambooHost()
        h.dispatch(InkbambooEvent.DataReady(40))
        h.dispatch(InkbambooEvent.SetTone(-0.3f))
        assertEquals(0f, h.state.spec.inkTone, 0.0001f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `crowded bamboo marks too full and degrades`() {
        val h = InkbambooHost()
        h.dispatch(InkbambooEvent.DataReady(120))
        h.dispatch(InkbambooEvent.SetTone(1f))
        assertEquals(1f, h.state.balance, 0.0001f)
        assertTrue(h.state.tooFull)
        assertEquals(1, h.stats.tooFullCount)
        assertEquals(InkbambooStage.Degraded, h.stage)
    }

    @Test
    fun `re-issuing either setter while too full does not double count`() {
        val h = InkbambooHost()
        h.dispatch(InkbambooEvent.DataReady(120))
        h.dispatch(InkbambooEvent.SetTone(1f))
        assertEquals(1, h.stats.tooFullCount)
        // 同态再发竹节与墨色：过满仍成立，边沿不再累计，计数不再增加。
        h.dispatch(InkbambooEvent.DataReady(110))
        h.dispatch(InkbambooEvent.SetTone(0.9f))
        assertTrue(h.state.tooFull)
        assertEquals(1, h.stats.tooFullCount)
    }

    @Test
    fun `repeated node event is idempotent`() {
        val h = InkbambooHost()
        h.dispatch(InkbambooEvent.DataReady(40))
        h.dispatch(InkbambooEvent.SetTone(0.5f))
        h.dispatch(InkbambooEvent.DataReady(40))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkbambooMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `repeated tone event is idempotent`() {
        val h = InkbambooHost()
        h.dispatch(InkbambooEvent.DataReady(40))
        h.dispatch(InkbambooEvent.SetTone(0.5f))
        val before = h.stats.successCount
        h.dispatch(InkbambooEvent.SetTone(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkbambooMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.stats.successCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkbambooHost()
        h.dispatch(InkbambooEvent.DataReady(40))
        h.dispatch(InkbambooEvent.SetTone(0.5f))
        h.dispatch(InkbambooEvent.Reset)
        assertEquals(InkbambooStage.Empty, h.stage)
        assertEquals(0f, h.state.balance, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkbambooHost()
        h.dispatch(InkbambooEvent.DataReady(150))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkbambooStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `set tone before node is rejected`() {
        val h = InkbambooHost()
        h.dispatch(InkbambooEvent.SetTone(0.5f))
        assertEquals(InkbambooStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkbambooMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite tone lands failed and rejected`() {
        val h = InkbambooHost()
        h.dispatch(InkbambooEvent.DataReady(40))
        h.dispatch(InkbambooEvent.SetTone(Float.NaN))
        assertEquals(InkbambooStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        h.dispatch(InkbambooEvent.SetTone(0.5f))
        assertEquals(InkbambooStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `sparse bamboo is not too full`() {
        val h = InkbambooHost()
        h.dispatch(InkbambooEvent.DataReady(20))
        h.dispatch(InkbambooEvent.SetTone(0.2f))
        assertEquals(0.235f, h.state.balance, 0.0001f)
        assertFalse(h.state.tooFull)
        assertEquals(0, h.stats.tooFullCount)
    }

    @Test
    fun `failed reason names ink tone field`() {
        val h = InkbambooHost()
        h.dispatch(InkbambooEvent.DataReady(40))
        h.dispatch(InkbambooEvent.SetTone(Float.NaN))
        assertTrue(h.reason!!.contains("墨色"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkbambooHost()
        h.dispatch(InkbambooEvent.DataReady(40))
        h.dispatch(InkbambooEvent.SetTone(Float.POSITIVE_INFINITY))
        h.dispatch(InkbambooEvent.Reset)
        assertEquals(InkbambooStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkbambooMark.PLAIN, h.lastMark)
    }
}
