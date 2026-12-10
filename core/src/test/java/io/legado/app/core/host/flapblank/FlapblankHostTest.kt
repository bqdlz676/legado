package io.legado.app.core.host.flapblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 护封空态单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class FlapblankHostTest {

    @Test
    fun `fresh host starts ready with none entry`() {
        val h = FlapblankHost()
        assertEquals(FlapblankStage.Ready, h.stage)
        assertFalse(h.state.active)
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals("", h.state.entry.textKey)
    }

    @Test
    fun `normal parameters evaluate ready with no blank`() {
        val h = FlapblankHost()
        h.dispatch(FlapblankEvent.Evaluate(300, 40, 2, 1000L))
        assertEquals(FlapblankStage.Ready, h.stage)
        assertFalse(h.state.active)
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals(FlapblankMark.PLAIN, h.lastMark)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `zero cover width reports no cover blank`() {
        val h = FlapblankHost()
        h.dispatch(FlapblankEvent.Evaluate(0, 40, 2, 1000L))
        assertTrue(h.state.active)
        assertEquals(BlankKind.NO_COVER_WIDE, h.state.kind)
        assertEquals("flap.blank.no_cover", h.state.entry.textKey)
        assertEquals(FlapblankStage.Empty, h.stage)
        assertEquals(1, h.stats.noCoverCount)
    }

    @Test
    fun `zero flap width reports no flap blank`() {
        val h = FlapblankHost()
        h.dispatch(FlapblankEvent.Evaluate(300, 0, 2, 1000L))
        assertTrue(h.state.active)
        assertEquals(BlankKind.NO_FLAP_WIDE, h.state.kind)
        assertEquals("flap.blank.no_flap", h.state.entry.textKey)
        assertEquals(1, h.stats.noFlapCount)
    }

    @Test
    fun `zero paper thickness reports bad paper blank`() {
        val h = FlapblankHost()
        h.dispatch(FlapblankEvent.Evaluate(300, 40, 0, 1000L))
        assertTrue(h.state.active)
        assertEquals(BlankKind.BAD_PAPER, h.state.kind)
        assertEquals("flap.blank.bad_paper", h.state.entry.textKey)
        assertEquals(1, h.stats.badPaperCount)
    }

    @Test
    fun `negative cover enters failed`() {
        val h = FlapblankHost()
        h.dispatch(FlapblankEvent.Evaluate(-1, 40, 2, 1000L))
        assertEquals(FlapblankStage.Failed, h.stage)
        assertEquals(FlapblankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `negative flap enters failed`() {
        val h = FlapblankHost()
        h.dispatch(FlapblankEvent.Evaluate(300, -4, 2, 1000L))
        assertEquals(FlapblankStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative paper enters failed`() {
        val h = FlapblankHost()
        h.dispatch(FlapblankEvent.Evaluate(300, 40, -2, 1000L))
        assertEquals(FlapblankStage.Failed, h.stage)
    }

    @Test
    fun `cover zero wins over flap and paper zero`() {
        val h = FlapblankHost()
        h.dispatch(FlapblankEvent.Evaluate(0, 0, 0, 1000L))
        assertEquals(BlankKind.NO_COVER_WIDE, h.state.kind)
    }

    @Test
    fun `flap zero wins over paper zero`() {
        val h = FlapblankHost()
        h.dispatch(FlapblankEvent.Evaluate(300, 0, 0, 1000L))
        assertEquals(BlankKind.NO_FLAP_WIDE, h.state.kind)
    }

    @Test
    fun `blank entry carries nonempty suggestion`() {
        val h = FlapblankHost()
        h.dispatch(FlapblankEvent.Evaluate(300, 0, 2, 1000L))
        assertTrue(h.state.entry.suggestion.isNotEmpty())
    }

    @Test
    fun `blank hint carries the offending value`() {
        val h = FlapblankHost()
        h.dispatch(FlapblankEvent.Evaluate(300, 0, 2, 1000L))
        assertTrue(h.state.entry.hint.contains("flapW=0"))
    }

    @Test
    fun `reset returns ready none and keeps stats`() {
        val h = FlapblankHost()
        h.dispatch(FlapblankEvent.Evaluate(0, 40, 2, 1000L))
        h.dispatch(FlapblankEvent.Reset)
        assertEquals(FlapblankStage.Ready, h.stage)
        assertFalse(h.state.active)
        assertEquals(BlankKind.NONE, h.state.kind)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(FlapblankMark.RESET, h.lastMark)
    }

    @Test
    fun `failed later events are rejected`() {
        val h = FlapblankHost()
        h.dispatch(FlapblankEvent.Evaluate(-1, 40, 2, 1000L))
        h.dispatch(FlapblankEvent.Evaluate(300, 40, 2, 1001L))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(FlapblankMark.REJECTED, h.lastMark)
    }

    @Test
    fun `blank counter totals each classified kind`() {
        val h = FlapblankHost()
        h.dispatch(FlapblankEvent.Evaluate(0, 40, 2, 1000L))
        h.dispatch(FlapblankEvent.Evaluate(300, 0, 2, 1001L))
        h.dispatch(FlapblankEvent.Evaluate(300, 40, 0, 1002L))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["blankCount"])
        assertEquals(1, snap["noCoverCount"])
        assertEquals(1, snap["noFlapCount"])
        assertEquals(1, snap["badPaperCount"])
    }

    @Test
    fun `none entry holds empty strings`() {
        val entry = BlankEntry.none()
        assertEquals("", entry.textKey)
        assertEquals("", entry.suggestion)
        assertEquals("", entry.hint)
    }

    @Test
    fun `综合批次分项计数快照键与打点时间戳`() {
        val h = FlapblankHost()
        h.dispatch(FlapblankEvent.Evaluate(300, 40, 2, 1000L))
        h.dispatch(FlapblankEvent.Evaluate(0, 40, 2, 1001L))
        h.dispatch(FlapblankEvent.Evaluate(300, 0, 2, 1002L))
        h.dispatch(FlapblankEvent.Evaluate(300, 40, 0, 1003L))
        h.dispatch(FlapblankEvent.Evaluate(-1, 40, 2, 1004L))
        val s = h.stats
        assertEquals(5, s.eventTotal)
        assertEquals(1, s.successCount)
        assertEquals(3, s.blankCount)
        assertEquals(1, s.noCoverCount)
        assertEquals(1, s.noFlapCount)
        assertEquals(1, s.badPaperCount)
        assertEquals(1, s.failedCount)
        assertEquals(0, s.rejectedCount)
        assertEquals(1003L, s.lastSeenMs)
        val snap = s.snapshot()
        assertEquals(8, snap.size)
        assertTrue(snap.containsKey("eventTotal"))
        assertTrue(snap.containsKey("successCount"))
        assertTrue(snap.containsKey("failedCount"))
    }

    @Test
    fun `复位保留分项计数挡回事件不改时间戳`() {
        val h = FlapblankHost()
        h.dispatch(FlapblankEvent.Evaluate(300, 40, 2, 2000L))
        h.dispatch(FlapblankEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.successCount)
        assertEquals(2000L, h.stats.lastSeenMs)

        val h3 = FlapblankHost()
        h3.dispatch(FlapblankEvent.Evaluate(-1, 40, 2, 3000L))
        h3.dispatch(FlapblankEvent.Evaluate(300, 40, 2, 3001L))
        assertEquals(1, h3.stats.rejectedCount)
        assertEquals(FlapblankStage.Failed, h3.stage)
        assertEquals(0L, h3.stats.lastSeenMs)
    }
}
