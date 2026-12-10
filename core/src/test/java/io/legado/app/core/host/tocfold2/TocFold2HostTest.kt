package io.legado.app.core.host.tocfold2

import io.legado.app.core.host.tocfold2.Fold2Event
import io.legado.app.core.host.tocfold2.Fold2Mark
import io.legado.app.core.host.tocfold2.Fold2Stage
import io.legado.app.core.host.tocfold2.TocFold2Host
import io.legado.app.core.host.tocfold2.TocFold2Row
import io.legado.app.core.host.tocfold2.TocFold2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 目录折叠（tocfold2）单测：逐条对照判据，断言均为具体值——改坏行为即变红。
 */
class TocFold2HostTest {

    private fun host() = TocFold2Host()

    private fun sample(): List<TocFold2Row> = listOf(
        TocFold2Row("r", "卷首", 1, ""),
        TocFold2Row("a", "第一章", 2, "r"),
        TocFold2Row("a1", "第一节", 3, "a"),
        TocFold2Row("b", "第二章", 2, "r"),
    )

    @Test
    fun `ready keeps all rows visible in input order`() {
        val h = host()
        h.dispatch(Fold2Event.DataReady(sample(), 1000L))
        assertEquals(Fold2Stage.Ready, h.stage)
        assertEquals(listOf("r", "a", "a1", "b"), h.state.visibleRows.map { it.rowId })
        assertEquals(4, h.visibleCount)
    }

    @Test
    fun `indent equals normalized level minus one`() {
        val h = host()
        h.dispatch(Fold2Event.DataReady(sample(), 1000L))
        val byId = h.state.visibleRows.associateBy { it.rowId }
        assertEquals(0, byId.getValue("r").indent)
        assertEquals(1, byId.getValue("a").indent)
        assertEquals(2, byId.getValue("a1").indent)
    }

    @Test
    fun `toggle hides subtree but keeps sibling visible`() {
        val h = host()
        h.dispatch(Fold2Event.DataReady(sample(), 1000L))
        h.dispatch(Fold2Event.Toggle("a", 1001L))
        assertEquals(listOf("r", "a", "b"), h.state.visibleRows.map { it.rowId })
        assertFalse(h.state.visibleRows.map { it.rowId }.contains("a1"))
    }

    @Test
    fun `collapsed row itself stays visible`() {
        val h = host()
        h.dispatch(Fold2Event.DataReady(sample(), 1000L))
        h.dispatch(Fold2Event.Toggle("r", 1001L))
        val ids = h.state.visibleRows.map { it.rowId }
        assertTrue(ids.contains("r"))
        assertEquals(1, ids.size)
    }

    @Test
    fun `visible order preserved after collapse then expand`() {
        val h = host()
        h.dispatch(Fold2Event.DataReady(sample(), 1000L))
        h.dispatch(Fold2Event.Toggle("r", 1001L))
        h.dispatch(Fold2Event.Toggle("r", 1002L))
        assertEquals(listOf("r", "a", "a1", "b"), h.state.visibleRows.map { it.rowId })
    }

    @Test
    fun `collapse all only collapses rows having children`() {
        val h = host()
        h.dispatch(Fold2Event.DataReady(sample(), 1000L))
        h.dispatch(Fold2Event.CollapseAll)
        assertEquals(setOf("r", "a"), h.state.collapsed)
        assertFalse(h.state.collapsed.contains("b"))
    }

    @Test
    fun `expand all clears collapsed set`() {
        val h = host()
        h.dispatch(Fold2Event.DataReady(sample(), 1000L))
        h.dispatch(Fold2Event.CollapseAll)
        h.dispatch(Fold2Event.ExpandAll)
        assertTrue(h.state.collapsed.isEmpty())
    }

    @Test
    fun `parent collapse restores child own fold state on expand`() {
        val h = host()
        h.dispatch(Fold2Event.DataReady(sample(), 1000L))
        h.dispatch(Fold2Event.Toggle("a", 1001L))
        h.dispatch(Fold2Event.Toggle("r", 1002L))
        assertEquals(listOf("r"), h.state.visibleRows.map { it.rowId })
        h.dispatch(Fold2Event.Toggle("r", 1003L))
        assertTrue(h.state.collapsed.contains("a"))
        assertTrue(h.state.visibleRows.map { it.rowId }.contains("b"))
        assertFalse(h.state.visibleRows.map { it.rowId }.contains("a1"))
    }

    @Test
    fun `cycle parent ids degrade to root and never loop`() {
        val h = host()
        val raw = listOf(
            TocFold2Row("a", "甲", 1, "b"),
            TocFold2Row("b", "乙", 1, "a"),
        )
        h.dispatch(Fold2Event.DataReady(raw, 1000L))
        assertEquals(Fold2Stage.Degraded, h.stage)
        assertTrue(h.stats.cycleCount >= 2)
        h.state.rows.forEach { assertEquals("", it.parentId) }
    }

    @Test
    fun `empty data ready settles empty`() {
        val h = host()
        h.dispatch(Fold2Event.DataReady(emptyList(), 1000L))
        assertEquals(Fold2Stage.Empty, h.stage)
        assertTrue(h.state.visibleRows.isEmpty())
        assertEquals(0, h.visibleCount)
    }

    @Test
    fun `data missing settles failed with reason`() {
        val h = host()
        h.dispatch(Fold2Event.DataMissing("toc offline", 1000L))
        assertEquals(Fold2Stage.Failed, h.stage)
        assertEquals("toc offline", h.reason)
        assertEquals(Fold2Mark.INVALID, h.lastMark)
    }

    @Test
    fun `toggle unknown id rejects without changing state`() {
        val h = host()
        h.dispatch(Fold2Event.DataReady(sample(), 1000L))
        val before = h.state.visibleRows.map { it.rowId }
        h.dispatch(Fold2Event.Toggle("ghost", 1001L))
        assertEquals(Fold2Mark.INVALID, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(before, h.state.visibleRows.map { it.rowId })
    }

    @Test
    fun `reset clears rows and collapsed back to empty`() {
        val h = host()
        h.dispatch(Fold2Event.DataReady(sample(), 1000L))
        h.dispatch(Fold2Event.Toggle("a", 1001L))
        h.dispatch(Fold2Event.Reset)
        assertEquals(Fold2Stage.Empty, h.stage)
        assertTrue(h.state.rows.isEmpty())
        assertTrue(h.state.collapsed.isEmpty())
    }

    @Test
    fun `level out of range is clamped and counted`() {
        val h = host()
        h.dispatch(Fold2Event.DataReady(listOf(TocFold2Row("r", "卷首", 9, "")), 1000L))
        assertEquals(1, h.stats.clampedCount)
        // 超界夹值仅计 clamped；最终 level 取树形期望层级 want：无根父级 → 1。
        assertEquals(1, h.state.rows.first().level)
    }

    @Test
    fun `jump level mismatch counted invalid and normalized to expected`() {
        val h = host()
        val raw = listOf(
            TocFold2Row("r", "卷首", 1, ""),
            TocFold2Row("x", "跳级章", 3, "r"),
        )
        h.dispatch(Fold2Event.DataReady(raw, 1000L))
        assertEquals(Fold2Stage.Degraded, h.stage)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(2, h.state.rows.first { it.id == "x" }.level)
    }

    @Test
    fun `stats snapshot exposes stable keys`() {
        val snap: Map<String, Int> = TocFold2Stats.Empty.snapshot()
        assertEquals(0, snap["eventTotal"])
        assertTrue(snap.containsKey("cycleCount"))
        assertTrue(snap.containsKey("degradedCount"))
        assertTrue(snap.containsKey("clampedCount"))
    }

    @Test
    fun `now ms from event is recorded without system clock`() {
        val h = host()
        h.dispatch(Fold2Event.DataReady(sample(), 7777L))
        assertEquals(7777L, h.lastEventMs)
        h.dispatch(Fold2Event.Toggle("a", 8888L))
        assertEquals(8888L, h.lastEventMs)
    }
}
