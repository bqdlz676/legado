package io.legado.app.core.host.tocmark2

import io.legado.app.core.host.tocmark2.Mark2Event
import io.legado.app.core.host.tocmark2.Mark2Mark
import io.legado.app.core.host.tocmark2.Mark2Stage
import io.legado.app.core.host.tocmark2.Mark2Row
import io.legado.app.core.host.tocmark2.TocMark2Host
import io.legado.app.core.host.tocmark2.TocMark2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 章节定位（tocmark2）单测：断言父链、自动展开判定与展开后偏移的具体值。
 */
class TocMark2HostTest {

    private fun host() = TocMark2Host()

    private fun sample(): List<Mark2Row> = listOf(
        Mark2Row("r", "卷首", 1, ""),
        Mark2Row("a", "第一章", 2, "r"),
        Mark2Row("a1", "第一节", 3, "a"),
        Mark2Row("b", "第二章", 2, "r"),
    )

    @Test
    fun `focus root has empty chain and zero offset`() {
        val h = host()
        h.dispatch(Mark2Event.DataReady(sample(), 1000L))
        h.dispatch(Mark2Event.FocusAt(0, 1001L))
        assertTrue(h.state.chain.isEmpty())
        assertFalse(h.state.needExpand)
        assertEquals(0, h.state.offset)
    }

    @Test
    fun `focus child carries root in chain`() {
        val h = host()
        h.dispatch(Mark2Event.DataReady(sample(), 1000L))
        h.dispatch(Mark2Event.FocusAt(1, 1001L))
        assertEquals(listOf("r"), h.state.chain)
        assertFalse(h.state.needExpand)
        assertEquals(1, h.state.offset)
    }

    @Test
    fun `collapsed ancestor makes need expand true`() {
        val h = host()
        h.dispatch(Mark2Event.DataReady(sample(), 1000L))
        h.dispatch(Mark2Event.ToggleExpand("r", 1001L))
        h.dispatch(Mark2Event.FocusAt(1, 1002L))
        assertTrue(h.state.needExpand)
    }

    @Test
    fun `offset equals visible index after ancestor expansion`() {
        val h = host()
        h.dispatch(Mark2Event.DataReady(sample(), 1000L))
        h.dispatch(Mark2Event.FocusAt(3, 1001L))
        assertEquals(3, h.state.offset)
        assertEquals(listOf("r"), h.state.chain)
    }

    @Test
    fun `hidden focus offset computed as if ancestors expanded`() {
        val h = host()
        h.dispatch(Mark2Event.DataReady(sample(), 1000L))
        h.dispatch(Mark2Event.ToggleExpand("r", 1001L))
        h.dispatch(Mark2Event.FocusAt(2, 1002L))
        assertTrue(h.state.needExpand)
        assertEquals(2, h.state.offset)
    }

    @Test
    fun `focus at valid index stores index`() {
        val h = host()
        h.dispatch(Mark2Event.DataReady(sample(), 1000L))
        h.dispatch(Mark2Event.FocusAt(2, 1001L))
        assertEquals(2, h.state.focusIndex)
    }

    @Test
    fun `focus out of range rejects and keeps prior focus`() {
        val h = host()
        h.dispatch(Mark2Event.DataReady(sample(), 1000L))
        h.dispatch(Mark2Event.FocusAt(1, 1001L))
        h.dispatch(Mark2Event.FocusAt(9, 1002L))
        assertEquals(Mark2Mark.INVALID, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.state.focusIndex)
    }

    @Test
    fun `toggle expand unknown row rejects`() {
        val h = host()
        h.dispatch(Mark2Event.DataReady(sample(), 1000L))
        h.dispatch(Mark2Event.ToggleExpand("ghost", 1001L))
        assertEquals(Mark2Mark.INVALID, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `expanding ancestor clears need expand`() {
        val h = host()
        h.dispatch(Mark2Event.DataReady(sample(), 1000L))
        h.dispatch(Mark2Event.ToggleExpand("r", 1001L))
        h.dispatch(Mark2Event.FocusAt(1, 1002L))
        assertTrue(h.state.needExpand)
        h.dispatch(Mark2Event.ToggleExpand("r", 1003L))
        assertFalse(h.state.needExpand)
        assertEquals(1, h.stats.expandedCount)
    }

    @Test
    fun `chain ordered root to parent for deep focus`() {
        val h = host()
        h.dispatch(Mark2Event.DataReady(sample(), 1000L))
        h.dispatch(Mark2Event.FocusAt(2, 1001L))
        assertEquals(listOf("r", "a"), h.state.chain)
    }

    @Test
    fun `deep focus offset counts prior visible rows only`() {
        val h = host()
        h.dispatch(Mark2Event.DataReady(sample(), 1000L))
        h.dispatch(Mark2Event.FocusAt(2, 1001L))
        assertEquals(2, h.state.offset)
    }

    @Test
    fun `missing parent reference treated root and degrades`() {
        val h = host()
        val raw = listOf(
            Mark2Row("a", "孤章", 1, "ghost"),
        )
        h.dispatch(Mark2Event.DataReady(raw, 1000L))
        assertEquals(Mark2Stage.Degraded, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals("", h.state.rows.first().parentId)
    }

    @Test
    fun `empty rows settle empty`() {
        val h = host()
        h.dispatch(Mark2Event.DataReady(emptyList(), 1000L))
        assertEquals(Mark2Stage.Empty, h.stage)
        assertEquals(-1, h.state.offset)
        assertEquals(-1, h.state.focusIndex)
    }

    @Test
    fun `data missing settles failed with reason`() {
        val h = host()
        h.dispatch(Mark2Event.DataMissing("load fail", 1000L))
        assertEquals(Mark2Stage.Failed, h.stage)
        assertEquals("load fail", h.reason)
    }

    @Test
    fun `reset clears focus and collapsed`() {
        val h = host()
        h.dispatch(Mark2Event.DataReady(sample(), 1000L))
        h.dispatch(Mark2Event.FocusAt(1, 1001L))
        h.dispatch(Mark2Event.Reset)
        assertEquals(Mark2Stage.Empty, h.stage)
        assertTrue(h.state.collapsed.isEmpty())
        assertEquals(-1, h.state.focusIndex)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val snap: Map<String, Int> = TocMark2Stats.Empty.snapshot()
        assertEquals(0, snap["eventTotal"])
        assertTrue(snap.containsKey("expandedCount"))
        assertTrue(snap.containsKey("invalidCount"))
        assertTrue(snap.containsKey("clampedCount"))
    }

    @Test
    fun `now ms from event is recorded`() {
        val h = host()
        h.dispatch(Mark2Event.DataReady(sample(), 5555L))
        assertEquals(5555L, h.lastEventMs)
        h.dispatch(Mark2Event.FocusAt(0, 6666L))
        assertEquals(6666L, h.lastEventMs)
    }

    @Test
    fun `negative focus index rejects`() {
        val h = host()
        h.dispatch(Mark2Event.DataReady(sample(), 1000L))
        h.dispatch(Mark2Event.FocusAt(-1, 1001L))
        assertEquals(Mark2Mark.INVALID, h.lastMark)
        assertEquals(-1, h.state.focusIndex)
    }
}
