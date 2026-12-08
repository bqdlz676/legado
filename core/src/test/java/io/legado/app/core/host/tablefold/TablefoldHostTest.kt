package io.legado.app.core.host.tablefold

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 展开单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TablefoldHostTest {

    private fun host() = TablefoldHost()

    private fun table(rows: List<List<String>>) = FoldTable(rows)

    @Test
    fun `same marker inherits above with inherited flag`() {
        val h = host()
        val state = h.expand(table(listOf(listOf("蜀"), listOf("同上"))), 1000L)
        val ready = state as TablefoldState.Ready
        val cell = ready.cells[1][0]
        assertEquals("蜀", cell.text)
        assertTrue(cell.inherited)
        assertEquals(0, cell.originRow)
        assertEquals(0, cell.originCol)
    }

    @Test
    fun `blank carries above without inherited flag`() {
        val h = host()
        val state = h.expand(table(listOf(listOf("甲"), listOf(""))), 1000L)
        val ready = state as TablefoldState.Ready
        val cell = ready.cells[1][0]
        assertEquals("甲", cell.text)
        assertFalse(cell.inherited)
        assertEquals(0, cell.originRow)
    }

    @Test
    fun `own cell resets provenance source`() {
        val h = host()
        val state = h.expand(table(listOf(listOf("甲"), listOf("乙"), listOf("同上"))), 1000L)
        val ready = state as TablefoldState.Ready
        val cell = ready.cells[2][0]
        assertEquals("乙", cell.text)
        assertEquals(1, cell.originRow)
        assertTrue(cell.inherited)
    }

    @Test
    fun `top blank unresolved degrades`() {
        val h = host()
        val state = h.expand(table(listOf(listOf(""), listOf("甲"))), 1000L)
        val degraded = state as TablefoldState.Degraded
        assertEquals(1, degraded.unresolved)
        assertEquals("", degraded.cells[0][0].text)
        assertEquals(0, degraded.cells[0][0].originRow)
    }

    @Test
    fun `top same marker unresolved degrades`() {
        val h = host()
        val state = h.expand(table(listOf(listOf("同上"), listOf("乙"))), 1000L)
        val degraded = state as TablefoldState.Degraded
        assertEquals(1, degraded.unresolved)
        assertFalse(degraded.cells[0][0].inherited)
    }

    @Test
    fun `provenance points to first establishing cell`() {
        val h = host()
        val state = h.expand(table(listOf(listOf("甲", "x"), listOf("同上", ""))), 1000L)
        val ready = state as TablefoldState.Ready
        assertEquals(0, ready.cells[1][0].originCol)
        assertEquals(1, ready.cells[1][1].originCol)
        assertEquals("x", ready.cells[1][1].text)
    }

    @Test
    fun `columns keep independent inheritance`() {
        val h = host()
        val state = h.expand(table(listOf(listOf("甲", "乙"), listOf("同上", ""))), 1000L)
        val ready = state as TablefoldState.Ready
        assertEquals("甲", ready.cells[1][0].text)
        assertEquals("乙", ready.cells[1][1].text)
    }

    @Test
    fun `ragged row fails`() {
        val h = host()
        val state = h.expand(table(listOf(listOf("a", "b"), listOf("c"))), 1000L)
        val failed = state as TablefoldState.Failed
        assertTrue(failed.reason.contains("width"))
        assertEquals(TablefoldStage.Failed, h.stage())
    }

    @Test
    fun `empty row fails`() {
        val h = host()
        val state = h.expand(table(listOf(emptyList())), 1000L)
        assertTrue(state is TablefoldState.Failed)
    }

    @Test
    fun `empty rows yields empty state`() {
        val h = host()
        val state = h.expand(table(emptyList()), 1000L)
        assertTrue(state is TablefoldState.Empty)
        assertEquals(TablefoldStage.Empty, h.stage())
    }

    @Test
    fun `hit stats accumulate folded cells and probe time`() {
        val h = host()
        h.expand(table(listOf(listOf("a", "b"), listOf("同上", ""))), 1000L)
        val snap = h.stats().snapshot()
        assertEquals(1, snap.probes)
        assertEquals(4, snap.foldedCells)
        assertEquals(0, snap.misses)
        assertEquals(1000L, snap.lastProbeMs)
    }

    @Test
    fun `stats merge sums fields and takes later time`() {
        val a = TablefoldStats.Empty.bumpProbe(1000L).bumpHit(2)
        val b = TablefoldStats.Empty.bumpProbe(2000L).bumpMiss()
        val merged = a.merge(b)
        assertEquals(
            TablefoldSnapshot(probes = 2, foldedCells = 2, misses = 1, lastProbeMs = 2000L),
            merged.snapshot(),
        )
    }

    @Test
    fun `failed host recovers on next valid table`() {
        val h = host()
        h.expand(table(listOf(listOf("a", "b"), listOf("c"))), 1000L)
        h.expand(table(listOf(listOf("a", "b"), listOf("c", "d"))), 2000L)
        assertEquals(TablefoldStage.Ready, h.stage())
        assertEquals(1, h.stats().misses)
        assertEquals(2, h.stats().probes)
    }

    @Test
    fun `consecutive empty rows tally misses`() {
        val h = host()
        h.expand(table(emptyList()), 1000L)
        h.expand(table(emptyList()), 2000L)
        assertEquals(TablefoldStage.Empty, h.stage())
        assertEquals(2, h.stats().probes)
        assertEquals(2, h.stats().misses)
    }

    @Test
    fun `degraded unresolved counts as hit not miss`() {
        val h = host()
        h.expand(table(listOf(listOf(""), listOf("甲"))), 1000L)
        val snap = h.stats().snapshot()
        assertEquals(1, snap.probes)
        assertEquals(0, snap.misses)
        assertEquals(1, (h.state() as TablefoldState.Degraded).unresolved)
    }

    @Test
    fun `mixed batch tally matches probes hits misses`() {
        val h = host()
        h.expand(table(listOf(listOf("a", "b"), listOf("同上", ""))), 1000L)
        h.expand(table(listOf(listOf("a", "b"), listOf("c"))), 2000L)
        h.expand(table(emptyList()), 3000L)
        val snap = h.stats().snapshot()
        assertEquals(3, snap.probes)
        assertEquals(2, snap.misses)
        assertEquals(4, snap.foldedCells)
    }
}
