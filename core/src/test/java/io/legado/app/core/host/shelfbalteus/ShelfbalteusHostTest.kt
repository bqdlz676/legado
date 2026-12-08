package io.legado.app.core.host.shelfbalteus

import io.legado.app.core.host.shelfbalteus.ShelfbalteusEvent
import io.legado.app.core.host.shelfbalteus.ShelfbalteusHost
import io.legado.app.core.host.shelfbalteus.ShelfbalteusMark
import io.legado.app.core.host.shelfbalteus.ShelfbalteusStage
import io.legado.app.core.host.shelfbalteus.ShelfbalteusStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 腰线状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfbalteusHostTest {

    @Test
    fun `fresh host is empty with zero cinch`() {
        val h = ShelfbalteusHost()
        assertEquals(ShelfbalteusStage.Empty, h.stage)
        assertEquals(0f, h.state.cinch, 1e-6f)
        assertFalse(h.state.stepped)
    }

    @Test
    fun `set waist lands ready with stored waist`() {
        val h = ShelfbalteusHost()
        h.dispatch(ShelfbalteusEvent.SetWaist(80f))
        assertEquals(ShelfbalteusStage.Ready, h.stage)
        assertEquals(80f, h.state.spec.waistHeightMm, 1e-6f)
    }

    @Test
    fun `joints before waist is rejected`() {
        val h = ShelfbalteusHost()
        h.dispatch(ShelfbalteusEvent.SetJoints(6))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfbalteusMark.REJECTED, h.lastMark)
        assertEquals(ShelfbalteusStage.Empty, h.stage)
    }

    @Test
    fun `waist below lower bound clamps to eight`() {
        val h = ShelfbalteusHost()
        h.dispatch(ShelfbalteusEvent.SetWaist(4f))
        assertEquals(8f, h.state.spec.waistHeightMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfbalteusMark.CLAMPED, h.lastMark)
        assertEquals(ShelfbalteusStage.Degraded, h.stage)
    }

    @Test
    fun `waist above upper bound clamps to one sixty`() {
        val h = ShelfbalteusHost()
        h.dispatch(ShelfbalteusEvent.SetWaist(200f))
        assertEquals(160f, h.state.spec.waistHeightMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `joints below lower bound clamps to one`() {
        val h = ShelfbalteusHost()
        h.dispatch(ShelfbalteusEvent.SetWaist(80f))
        h.dispatch(ShelfbalteusEvent.SetJoints(0))
        assertEquals(1, h.state.spec.jointCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfbalteusMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `joints above upper bound clamps to twenty`() {
        val h = ShelfbalteusHost()
        h.dispatch(ShelfbalteusEvent.SetWaist(80f))
        h.dispatch(ShelfbalteusEvent.SetJoints(25))
        assertEquals(20, h.state.spec.jointCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `joints multiple of three flags stepped`() {
        val h = ShelfbalteusHost()
        h.dispatch(ShelfbalteusEvent.SetWaist(80f))
        h.dispatch(ShelfbalteusEvent.SetJoints(3))
        assertTrue(h.state.stepped)
        assertEquals(1, h.stats.steppedCount)
        assertEquals(ShelfbalteusMark.STEPPED, h.lastMark)
        assertEquals(ShelfbalteusStage.Degraded, h.stage)
    }

    @Test
    fun `joints two does not step and joints six does`() {
        val h = ShelfbalteusHost()
        h.dispatch(ShelfbalteusEvent.SetWaist(80f))
        h.dispatch(ShelfbalteusEvent.SetJoints(2))
        assertFalse(h.state.stepped)
        assertEquals(ShelfbalteusStage.Ready, h.stage)
        h.dispatch(ShelfbalteusEvent.SetJoints(6))
        assertTrue(h.state.stepped)
    }

    @Test
    fun `cinch formula matches manual value`() {
        val h = ShelfbalteusHost()
        h.dispatch(ShelfbalteusEvent.SetWaist(80f))
        h.dispatch(ShelfbalteusEvent.SetJoints(10))
        assertEquals(0.5f, h.state.cinch, 1e-6f)
        assertFalse(h.state.stepped)
    }

    @Test
    fun `same waist and joints repeated is idempotent`() {
        val h = ShelfbalteusHost()
        h.dispatch(ShelfbalteusEvent.SetWaist(80f))
        h.dispatch(ShelfbalteusEvent.SetJoints(10))
        h.dispatch(ShelfbalteusEvent.SetWaist(80f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfbalteusMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `non finite waist fails to failed`() {
        val h = ShelfbalteusHost()
        h.dispatch(ShelfbalteusEvent.SetWaist(Float.NaN))
        assertEquals(ShelfbalteusStage.Failed, h.stage)
        assertEquals(ShelfbalteusMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.failedCount)
        assertEquals(0, h.stats.rejectedCount)
    }

    @Test
    fun `after failed later events are rejected`() {
        val h = ShelfbalteusHost()
        h.dispatch(ShelfbalteusEvent.SetWaist(Float.POSITIVE_INFINITY))
        h.dispatch(ShelfbalteusEvent.SetWaist(20f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfbalteusMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset clears state but keeps accumulated stats`() {
        val h = ShelfbalteusHost()
        h.dispatch(ShelfbalteusEvent.SetWaist(80f))
        h.dispatch(ShelfbalteusEvent.SetJoints(10))
        h.dispatch(ShelfbalteusEvent.Reset)
        assertEquals(ShelfbalteusStage.Empty, h.stage)
        assertEquals(8f, h.state.spec.waistHeightMm, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `full range input saturates cinch to one`() {
        val h = ShelfbalteusHost()
        h.dispatch(ShelfbalteusEvent.SetWaist(160f))
        h.dispatch(ShelfbalteusEvent.SetJoints(20))
        assertEquals(1f, h.state.cinch, 1e-6f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfbalteusHost()
        h.dispatch(ShelfbalteusEvent.SetWaist(80f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val emptySnap = ShelfbalteusStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：腰高等于下限 8mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `waist equal lower bound clamps neither`() {
        val h = ShelfbalteusHost()
        h.dispatch(ShelfbalteusEvent.SetWaist(8f))
        assertEquals(8f, h.state.spec.waistHeightMm, 1e-6f)
        assertEquals(ShelfbalteusMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：接缝数等于上限 20 不钳制，不计 clamped。
    @Test
    fun `joints equal upper bound clamps neither`() {
        val h = ShelfbalteusHost()
        h.dispatch(ShelfbalteusEvent.SetWaist(80f))
        h.dispatch(ShelfbalteusEvent.SetJoints(20))
        assertEquals(20, h.state.spec.jointCount)
        assertEquals(0, h.stats.clampedCount)
    }
}
