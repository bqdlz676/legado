package io.legado.app.core.host.readingscriniolum

import io.legado.app.core.host.readingscriniolum.ReadingscriniolumEvent
import io.legado.app.core.host.readingscriniolum.ReadingscriniolumHost
import io.legado.app.core.host.readingscriniolum.ReadingscriniolumMark
import io.legado.app.core.host.readingscriniolum.ReadingscriniolumStage
import io.legado.app.core.host.readingscriniolum.ReadingscriniolumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卷册小架状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingscriniolumHostTest {

    private fun host() = ReadingscriniolumHost()

    private fun shelves(h: ReadingscriniolumHost, n: Int) {
        h.dispatch(ReadingscriniolumEvent.SetShelves(n))
    }

    private fun dust(h: ReadingscriniolumHost, v: Int) {
        h.dispatch(ReadingscriniolumEvent.SetDust(v))
    }

    @Test
    fun `initial host empty with zero order and not musty`() {
        val h = host()
        assertEquals(ReadingscriniolumStage.Empty, h.stage)
        assertEquals(0f, h.state.order, 1e-6f)
        assertFalse(h.state.musty)
        assertEquals(0, h.state.spec.shelves)
        assertEquals(0, h.state.spec.dust)
    }

    @Test
    fun `set shelves lands ready with plain mark`() {
        val h = host()
        shelves(h, 5)
        assertEquals(ReadingscriniolumStage.Ready, h.stage)
        assertEquals(ReadingscriniolumMark.PLAIN, h.lastMark)
        assertEquals(5, h.state.spec.shelves)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `ten shelves zero dust reaches full order`() {
        val h = host()
        shelves(h, 10)
        dust(h, 0)
        assertEquals(1f, h.state.order, 1e-6f)
        assertFalse(h.state.musty)
        assertEquals(ReadingscriniolumStage.Ready, h.stage)
    }

    @Test
    fun `one shelves full dust computes low order`() {
        val h = host()
        shelves(h, 1)
        dust(h, 100)
        assertEquals(0.04f, h.state.order, 1e-3f)
    }

    @Test
    fun `five shelves half dust computes half order`() {
        val h = host()
        shelves(h, 5)
        dust(h, 50)
        assertEquals(0.5f, h.state.order, 1e-6f)
        assertFalse(h.state.musty)
    }

    @Test
    fun `shelves below one and above ten both clamp`() {
        val h = host()
        shelves(h, 0)
        assertEquals(1, h.state.spec.shelves)
        shelves(h, 12)
        assertEquals(10, h.state.spec.shelves)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingscriniolumMark.CLAMPED, h.lastMark)
        assertEquals(ReadingscriniolumStage.Degraded, h.stage)
    }

    @Test
    fun `dust below zero and above one hundred both clamp`() {
        val h = host()
        shelves(h, 5)
        dust(h, -10)
        assertEquals(0, h.state.spec.dust)
        dust(h, 150)
        assertEquals(100, h.state.spec.dust)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `heavy dust marks musty and counts`() {
        val h = host()
        shelves(h, 5)
        dust(h, 70)
        assertTrue(h.state.musty)
        assertEquals(1, h.stats.mustyCount)
        assertEquals(ReadingscriniolumMark.MUSTY, h.lastMark)
        assertEquals(ReadingscriniolumStage.Degraded, h.stage)
    }

    @Test
    fun `dust at sixty stays not musty`() {
        val h = host()
        shelves(h, 5)
        dust(h, 60)
        assertFalse(h.state.musty)
        assertEquals(0, h.stats.mustyCount)
        assertEquals(ReadingscriniolumStage.Ready, h.stage)
    }

    @Test
    fun `dust before shelves rejected stays empty`() {
        val h = host()
        dust(h, 30)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingscriniolumMark.REJECTED, h.lastMark)
        assertEquals(ReadingscriniolumStage.Empty, h.stage)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `repeat same shelves is idempotent`() {
        val h = host()
        shelves(h, 5)
        val before = h.state.order
        shelves(h, 5)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingscriniolumMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.order, 1e-6f)
        assertEquals(5, h.state.spec.shelves)
    }

    @Test
    fun `repeat same dust is idempotent`() {
        val h = host()
        shelves(h, 5)
        dust(h, 50)
        dust(h, 50)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(50, h.state.spec.dust)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = host()
        shelves(h, 0)
        dust(h, 150)
        h.dispatch(ReadingscriniolumEvent.Reset)
        assertEquals(ReadingscriniolumStage.Empty, h.stage)
        assertFalse(h.state.musty)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = host()
        shelves(h, 0)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingscriniolumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `shelves at lower bound accepted plain`() {
        val h = host()
        shelves(h, 1)
        assertEquals(1, h.state.spec.shelves)
        assertEquals(0, h.stats.clampedCount)
        assertEquals(ReadingscriniolumMark.PLAIN, h.lastMark)
    }
}
