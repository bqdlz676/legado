package io.legado.app.core.host.crackwidth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 冰裂纹缝宽单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class CrackwidthHostTest {

    @Test
    fun `fresh host starts empty with zero width snapshot`() {
        val h = CrackwidthHost()
        assertEquals(CrackwidthStage.Empty, h.stage)
        assertEquals(0, h.state.crackWidth)
        assertEquals(0, h.state.lineWeight)
        assertFalse(h.state.visibleSeam)
        assertEquals(0, h.state.seamGap)
        assertFalse(h.state.tooThick)
        assertEquals(0, h.state.suggestedWidth)
    }

    @Test
    fun `ready seam wider than line shows gap`() {
        val h = CrackwidthHost()
        h.dispatch(CrackwidthEvent.SetWidth(4, 2, 1000L))
        assertEquals(CrackwidthStage.Ready, h.stage)
        assertTrue(h.state.visibleSeam)
        assertEquals(2, h.state.seamGap)
        assertFalse(h.state.tooThick)
        assertEquals(4, h.state.suggestedWidth)
        assertEquals(1, h.stats.successCount)
        assertEquals(CrackwidthMark.PLAIN, h.lastMark)
    }

    @Test
    fun `exact width match hides seam`() {
        val h = CrackwidthHost()
        h.dispatch(CrackwidthEvent.SetWidth(3, 3, 1000L))
        assertFalse(h.state.visibleSeam)
        assertEquals(0, h.state.seamGap)
        assertEquals(3, h.state.suggestedWidth)
    }

    @Test
    fun `crack narrower than line is invisible`() {
        val h = CrackwidthHost()
        h.dispatch(CrackwidthEvent.SetWidth(2, 5, 1000L))
        assertFalse(h.state.visibleSeam)
        assertEquals(0, h.state.seamGap)
        assertEquals(5, h.state.suggestedWidth)
        assertEquals(CrackwidthStage.Degraded, h.stage)
        assertEquals(CrackwidthMark.INVISIBLE, h.lastMark)
        assertEquals(1, h.stats.invisibleCount)
    }

    @Test
    fun `width over six is too thick`() {
        val h = CrackwidthHost()
        h.dispatch(CrackwidthEvent.SetWidth(8, 2, 1000L))
        assertTrue(h.state.tooThick)
        assertEquals(6, h.state.suggestedWidth)
        assertEquals(CrackwidthStage.Degraded, h.stage)
        assertEquals(CrackwidthMark.THICK, h.lastMark)
        assertEquals(1, h.stats.thickCount)
    }

    @Test
    fun `width exactly six is not thick`() {
        val h = CrackwidthHost()
        h.dispatch(CrackwidthEvent.SetWidth(6, 2, 1000L))
        assertFalse(h.state.tooThick)
        assertEquals(6, h.state.suggestedWidth)
    }

    @Test
    fun `zero crack width lands empty`() {
        val h = CrackwidthHost()
        h.dispatch(CrackwidthEvent.SetWidth(0, 2, 1000L))
        assertEquals(CrackwidthStage.Empty, h.stage)
        assertEquals(1, h.stats.emptyCount)
        assertEquals(CrackwidthMark.EMPTY, h.lastMark)
    }

    @Test
    fun `negative crack width enters failed`() {
        val h = CrackwidthHost()
        h.dispatch(CrackwidthEvent.SetWidth(-1, 2, 1000L))
        assertEquals(CrackwidthStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.failedCount)
        assertEquals(CrackwidthMark.INVALID, h.lastMark)
    }

    @Test
    fun `negative line weight enters failed`() {
        val h = CrackwidthHost()
        h.dispatch(CrackwidthEvent.SetWidth(4, -3, 1000L))
        assertEquals(CrackwidthStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `later events after failed are rejected`() {
        val h = CrackwidthHost()
        h.dispatch(CrackwidthEvent.SetWidth(-1, 2, 1000L))
        h.dispatch(CrackwidthEvent.SetWidth(4, 2, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(CrackwidthMark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated same spec is idempotent`() {
        val h = CrackwidthHost()
        h.dispatch(CrackwidthEvent.SetWidth(4, 2, 1000L))
        h.dispatch(CrackwidthEvent.SetWidth(4, 2, 1001L))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(CrackwidthMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.state.seamGap)
    }

    @Test
    fun `reset returns empty but keeps accumulated stats`() {
        val h = CrackwidthHost()
        h.dispatch(CrackwidthEvent.SetWidth(4, 2, 1000L))
        h.dispatch(CrackwidthEvent.Reset)
        assertEquals(CrackwidthStage.Empty, h.stage)
        // visibleSeam 为布尔字段（CrackwidthModel:21），reset 后回落 false
        assertFalse(h.state.visibleSeam)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(CrackwidthMark.RESET, h.lastMark)
    }

    @Test
    fun `thick and invisible combination downgrades both`() {
        val h = CrackwidthHost()
        h.dispatch(CrackwidthEvent.SetWidth(9, 10, 1000L))
        assertTrue(h.state.tooThick)
        assertFalse(h.state.visibleSeam)
        assertEquals(6, h.state.suggestedWidth)
        assertEquals(1, h.stats.thickCount)
        assertEquals(1, h.stats.invisibleCount)
    }

    @Test
    fun `unit width unit weight hides seam`() {
        val h = CrackwidthHost()
        h.dispatch(CrackwidthEvent.SetWidth(1, 1, 1000L))
        assertFalse(h.state.visibleSeam)
        assertEquals(1, h.state.suggestedWidth)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = CrackwidthHost()
        h.dispatch(CrackwidthEvent.SetWidth(4, 2, 1000L))
        h.dispatch(CrackwidthEvent.SetWidth(8, 2, 1001L))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["thickCount"])
        assertEquals(1, snap["successCount"])
        val emptySnap = CrackwidthStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
