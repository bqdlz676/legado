package io.legado.app.core.host.shelfcornice

import io.legado.app.core.host.shelfcornice.ShelfcorniceEvent
import io.legado.app.core.host.shelfcornice.ShelfcorniceHost
import io.legado.app.core.host.shelfcornice.ShelfcorniceMark
import io.legado.app.core.host.shelfcornice.ShelfcorniceStage
import io.legado.app.core.host.shelfcornice.ShelfcorniceStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架檐口线脚状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfcorniceHostTest {

    private fun host(): ShelfcorniceHost = ShelfcorniceHost()

    @Test
    fun `moulding below minimum clamped to one`() {
        val h = host()
        h.dispatch(ShelfcorniceEvent.SetMouldings(0))
        assertEquals(1, h.state.spec.mouldingCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfcorniceMark.CLAMPED, h.lastMark)
        assertEquals(ShelfcorniceStage.Degraded, h.stage)
    }

    @Test
    fun `moulding above maximum clamped to seven`() {
        val h = host()
        h.dispatch(ShelfcorniceEvent.SetMouldings(12))
        assertEquals(7, h.state.spec.mouldingCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `projection before moulding rejected`() {
        val h = host()
        h.dispatch(ShelfcorniceEvent.SetProjection(40f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcorniceMark.REJECTED, h.lastMark)
        assertEquals(ShelfcorniceStage.Empty, h.stage)
    }

    @Test
    fun `projection below minimum clamped to ten`() {
        val h = host()
        h.dispatch(ShelfcorniceEvent.SetMouldings(4))
        h.dispatch(ShelfcorniceEvent.SetProjection(2f))
        assertEquals(10f, h.state.spec.projectionMm, 0f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `projection above maximum clamped to ninety`() {
        val h = host()
        h.dispatch(ShelfcorniceEvent.SetMouldings(4))
        h.dispatch(ShelfcorniceEvent.SetProjection(120f))
        assertEquals(90f, h.state.spec.projectionMm, 0f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `rhythm reaches one at full mouldings and projection`() {
        val h = host()
        h.dispatch(ShelfcorniceEvent.SetMouldings(7))
        h.dispatch(ShelfcorniceEvent.SetProjection(90f))
        assertEquals(1f, h.state.rhythm, 0f)
    }

    @Test
    fun `rhythm near zero at minimal mouldings and projection`() {
        val h = host()
        h.dispatch(ShelfcorniceEvent.SetMouldings(1))
        h.dispatch(ShelfcorniceEvent.SetProjection(10f))
        val expected = 1f / 7f * 0.6f + 10f / 90f * 0.4f
        assertEquals(expected, h.state.rhythm, 1e-6f)
    }

    @Test
    fun `dusty true when projection above seventy`() {
        val h = host()
        h.dispatch(ShelfcorniceEvent.SetMouldings(4))
        h.dispatch(ShelfcorniceEvent.SetProjection(80f))
        assertTrue(h.state.dusty)
        assertEquals(1, h.stats.dustyCount)
        assertEquals(ShelfcorniceMark.DUSTY, h.lastMark)
        assertEquals(ShelfcorniceStage.Degraded, h.stage)
    }

    @Test
    fun `dusty false when projection below seventy`() {
        val h = host()
        h.dispatch(ShelfcorniceEvent.SetMouldings(4))
        h.dispatch(ShelfcorniceEvent.SetProjection(50f))
        assertFalse(h.state.dusty)
        assertEquals(0, h.stats.dustyCount)
    }

    @Test
    fun `dusty boundary equal seventy does not trigger`() {
        val h = host()
        h.dispatch(ShelfcorniceEvent.SetMouldings(4))
        h.dispatch(ShelfcorniceEvent.SetProjection(70f))
        assertFalse(h.state.dusty)
        assertEquals(0, h.stats.dustyCount)
    }

    @Test
    fun `repeated same moulding and projection counted idempotent`() {
        val h = host()
        h.dispatch(ShelfcorniceEvent.SetMouldings(4))
        h.dispatch(ShelfcorniceEvent.SetProjection(30f))
        h.dispatch(ShelfcorniceEvent.SetProjection(30f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfcorniceMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `reset clears cornice and returns empty`() {
        val h = host()
        h.dispatch(ShelfcorniceEvent.SetMouldings(5))
        h.dispatch(ShelfcorniceEvent.SetProjection(80f))
        h.dispatch(ShelfcorniceEvent.Reset)
        assertEquals(ShelfcorniceStage.Empty, h.stage)
        assertEquals(1, h.state.spec.mouldingCount)
        assertEquals(10f, h.state.spec.projectionMm, 0f)
        assertFalse(h.state.dusty)
    }

    @Test
    fun `ready stage for compliant spec`() {
        val h = host()
        h.dispatch(ShelfcorniceEvent.SetMouldings(4))
        h.dispatch(ShelfcorniceEvent.SetProjection(30f))
        assertEquals(ShelfcorniceStage.Ready, h.stage)
    }

    @Test
    fun `degraded stage persists after clamped input`() {
        val h = host()
        h.dispatch(ShelfcorniceEvent.SetMouldings(12))
        h.dispatch(ShelfcorniceEvent.SetProjection(30f))
        assertEquals(ShelfcorniceStage.Degraded, h.stage)
    }

    @Test
    fun `non finite projection enters failed and later events rejected`() {
        val h = host()
        h.dispatch(ShelfcorniceEvent.SetMouldings(4))
        h.dispatch(ShelfcorniceEvent.SetProjection(Float.NaN))
        assertEquals(ShelfcorniceStage.Failed, h.stage)
        assertEquals(ShelfcorniceMark.INVALID, h.lastMark)
        assertNotNull(h.reason)
        h.dispatch(ShelfcorniceEvent.SetProjection(30f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcorniceStage.Failed, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(ShelfcorniceEvent.SetMouldings(12))
        h.dispatch(ShelfcorniceEvent.SetProjection(80f))
        h.dispatch(ShelfcorniceEvent.SetProjection(80f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["dustyCount"])
        assertEquals(1, snap["idempotentCount"])
        val empty = ShelfcorniceStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }
}
