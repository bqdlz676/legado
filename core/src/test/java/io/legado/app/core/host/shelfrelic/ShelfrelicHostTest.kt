package io.legado.app.core.host.shelfrelic

import io.legado.app.core.host.shelfrelic.ShelfrelicEvent
import io.legado.app.core.host.shelfrelic.ShelfrelicHost
import io.legado.app.core.host.shelfrelic.ShelfrelicMark
import io.legado.app.core.host.shelfrelic.ShelfrelicStage
import io.legado.app.core.host.shelfrelic.ShelfrelicStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架遗珍状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfrelicHostTest {

    @Test
    fun `fresh host starts empty with zero rarity`() {
        val h = ShelfrelicHost()
        assertEquals(ShelfrelicStage.Empty, h.stage)
        assertEquals(0f, h.state.rarity, 0.0001f)
        assertFalse(h.state.locked)
    }

    @Test
    fun `moderate relic and total lands ready with computed rarity`() {
        val h = ShelfrelicHost()
        h.dispatch(ShelfrelicEvent.SetTotal(10))
        h.dispatch(ShelfrelicEvent.SetRelic(2))
        assertEquals(ShelfrelicStage.Ready, h.stage)
        assertEquals(0.2f, h.state.rarity, 0.0001f)
        assertFalse(h.state.locked)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `total above nine thousand nine hundred ninety nine clamps to max`() {
        val h = ShelfrelicHost()
        h.dispatch(ShelfrelicEvent.SetTotal(15000))
        assertEquals(9999, h.state.spec.totalCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfrelicStage.Degraded, h.stage)
    }

    @Test
    fun `total below one clamps to one`() {
        val h = ShelfrelicHost()
        h.dispatch(ShelfrelicEvent.SetTotal(-3))
        assertEquals(1, h.state.spec.totalCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `relic above total clamps back to total`() {
        val h = ShelfrelicHost()
        h.dispatch(ShelfrelicEvent.SetTotal(10))
        h.dispatch(ShelfrelicEvent.SetRelic(15))
        assertEquals(10, h.state.spec.relicCount)
        assertEquals(1, h.stats.clampedCount)
        assertTrue(h.state.locked)
    }

    @Test
    fun `negative relic clamps to zero`() {
        val h = ShelfrelicHost()
        h.dispatch(ShelfrelicEvent.SetTotal(10))
        h.dispatch(ShelfrelicEvent.SetRelic(-2))
        assertEquals(0, h.state.spec.relicCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `high rarity locks the relic`() {
        val h = ShelfrelicHost()
        h.dispatch(ShelfrelicEvent.SetTotal(10))
        h.dispatch(ShelfrelicEvent.SetRelic(4))
        assertEquals(0.4f, h.state.rarity, 0.0001f)
        assertTrue(h.state.locked)
        assertEquals(1, h.stats.lockedCount)
        assertEquals(ShelfrelicStage.Degraded, h.stage)
    }

    @Test
    fun `repeated relic event is idempotent`() {
        val h = ShelfrelicHost()
        h.dispatch(ShelfrelicEvent.SetTotal(10))
        h.dispatch(ShelfrelicEvent.SetRelic(2))
        val before = h.stats.successCount
        h.dispatch(ShelfrelicEvent.SetRelic(2))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfrelicMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.stats.successCount)
    }

    @Test
    fun `repeated total event is idempotent`() {
        val h = ShelfrelicHost()
        h.dispatch(ShelfrelicEvent.SetTotal(10))
        h.dispatch(ShelfrelicEvent.SetRelic(2))
        h.dispatch(ShelfrelicEvent.SetTotal(10))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfrelicMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfrelicHost()
        h.dispatch(ShelfrelicEvent.SetTotal(10))
        h.dispatch(ShelfrelicEvent.SetRelic(2))
        h.dispatch(ShelfrelicEvent.Reset)
        assertEquals(ShelfrelicStage.Empty, h.stage)
        assertEquals(0f, h.state.rarity, 0.0001f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfrelicHost()
        h.dispatch(ShelfrelicEvent.SetTotal(12000))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfrelicStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `relic event before total is rejected`() {
        val h = ShelfrelicHost()
        h.dispatch(ShelfrelicEvent.SetRelic(3))
        assertEquals(ShelfrelicStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfrelicMark.REJECTED, h.lastMark)
    }

    @Test
    fun `rarity exactly threshold is not locked`() {
        val h = ShelfrelicHost()
        h.dispatch(ShelfrelicEvent.SetTotal(10))
        h.dispatch(ShelfrelicEvent.SetRelic(3))
        assertEquals(0.3f, h.state.rarity, 0.0001f)
        assertFalse(h.state.locked)
        assertEquals(0, h.stats.lockedCount)
    }

    // 主路径：总册数等于下限 1 不钳制，回读总数，标记 PLAIN，不计 clamped。
    @Test
    fun `total equal lower bound clamps neither`() {
        val h = ShelfrelicHost()
        h.dispatch(ShelfrelicEvent.SetTotal(1))
        assertEquals(1, h.state.spec.totalCount)
        assertEquals(ShelfrelicMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：珍本册数等于上限 total（10/10）不钳制，回读册数，不计 clamped。
    @Test
    fun `relic equal upper bound clamps neither`() {
        val h = ShelfrelicHost()
        h.dispatch(ShelfrelicEvent.SetTotal(10))
        h.dispatch(ShelfrelicEvent.SetRelic(10))
        assertEquals(10, h.state.spec.relicCount)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `repeated total event does not re-count locked`() {
        val h = ShelfrelicHost()
        h.dispatch(ShelfrelicEvent.SetTotal(10))
        h.dispatch(ShelfrelicEvent.SetRelic(4))
        assertTrue(h.state.locked)
        assertEquals(1, h.stats.lockedCount)
        h.dispatch(ShelfrelicEvent.SetTotal(8))
        assertTrue(h.state.locked)
        assertEquals(1, h.stats.lockedCount)
    }
}
