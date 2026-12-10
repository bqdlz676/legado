package io.legado.app.core.host.tableread

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 读表单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class TablereadHostTest {

    private fun host() = TablereadHost()

    @Test
    fun `pipe delimiter splits three columns ready`() {
        val h = host()
        val state = h.parse("名|字|年\n甲|一|十二", 1000L)
        val ready = state as TablereadState.Ready
        assertEquals(3, ready.colCount)
        assertEquals(1, ready.headerLine)
        assertEquals(listOf("名", "字", "年"), ready.rows[0].cells)
    }

    @Test
    fun `tab delimiter splits columns`() {
        val h = host()
        val state = h.parse("州\t县\t乡\n蜀\t成都\t华阳", 1000L)
        val ready = state as TablereadState.Ready
        assertEquals(3, ready.colCount)
        assertEquals("蜀", ready.rows[1].cells[0])
    }

    @Test
    fun `fullwidth bar delimiter splits columns`() {
        val h = host()
        val state = h.parse("卷丨篇丨条\n经丨上丨一", 1000L)
        val ready = state as TablereadState.Ready
        assertEquals(3, ready.colCount)
        assertEquals("篇", ready.rows[0].cells[1])
    }

    @Test
    fun `blank lines dropped keep source line numbers`() {
        val h = host()
        val state = h.parse("名|字\n\n甲|一", 1000L)
        val ready = state as TablereadState.Ready
        assertEquals(2, ready.rows.size)
        assertEquals(1, ready.rows[0].line)
        assertEquals(3, ready.rows[1].line)
    }

    @Test
    fun `ragged widths degrade and report shortest line`() {
        val h = host()
        val state = h.parse("a|b|c\nd|e\nf|g|h", 1000L)
        val degraded = state as TablereadState.Degraded
        assertEquals(3, degraded.colCount)
        assertEquals(2, degraded.shortestLine)
        assertEquals(2, degraded.minWidth)
    }

    @Test
    fun `trailing delimiter keeps empty trailing cell`() {
        val h = host()
        val state = h.parse("a|b|\nc|d|", 1000L)
        val ready = state as TablereadState.Ready
        assertEquals(3, ready.colCount)
        assertEquals("", ready.rows[0].cells[2])
    }

    @Test
    fun `header line picks first width matching row`() {
        val h = host()
        val state = h.parse("x|y\na|b|c\nd|e|f", 1000L)
        val degraded = state as TablereadState.Degraded
        assertEquals(2, degraded.headerLine)
        assertEquals(3, degraded.colCount)
    }

    @Test
    fun `majority width wins regular column count`() {
        val h = host()
        val state = h.parse("a|b|c\nd|e|f\ng|h", 1000L)
        val degraded = state as TablereadState.Degraded
        assertEquals(3, degraded.colCount)
        assertEquals(2, degraded.minWidth)
    }

    @Test
    fun `text without delimiter fails`() {
        val h = host()
        val state = h.parse("整段没有分隔符的文字", 1000L)
        val failed = state as TablereadState.Failed
        assertTrue(failed.reason.contains("delimiter"))
        assertEquals(TablereadStage.Failed, h.stage())
    }

    @Test
    fun `blank text yields empty state`() {
        val h = host()
        val state = h.parse("   \n\t\n", 1000L)
        assertTrue(state is TablereadState.Empty)
        assertEquals(TablereadStage.Empty, h.stage())
    }

    @Test
    fun `mixed delimiters split per line`() {
        val h = host()
        val state = h.parse("a|b\tc\nd丨e丨f", 1000L)
        val ready = state as TablereadState.Ready
        assertEquals(3, ready.colCount)
        assertEquals(listOf("a", "b", "c"), ready.rows[0].cells)
    }

    @Test
    fun `hit stats accumulate parsed rows and probe time`() {
        val h = host()
        h.parse("a|b\nc|d\ne|f", 1000L)
        val snap = h.stats().snapshot()
        assertEquals(1, snap.probes)
        assertEquals(3, snap.parsedRows)
        assertEquals(0, snap.misses)
        assertEquals(1000L, snap.lastProbeMs)
    }

    @Test
    fun `stats merge sums fields and takes later time`() {
        val a = TablereadStats.Empty.bumpProbe(1000L).bumpHit(2)
        val b = TablereadStats.Empty.bumpProbe(2000L).bumpMiss()
        val merged = a.merge(b)
        assertEquals(
            TablereadSnapshot(probes = 2, parsedRows = 2, misses = 1, lastProbeMs = 2000L),
            merged.snapshot(),
        )
    }

    @Test
    fun `failed host recovers on next valid text`() {
        val h = host()
        h.parse("整段没有分隔符的文字", 1000L)
        h.parse("a|b\nc|d", 2000L)
        assertEquals(TablereadStage.Ready, h.stage())
        assertEquals(1, h.stats().misses)
        assertEquals(2, h.stats().probes)
    }

    @Test
    fun `consecutive blank text tally misses`() {
        val h = host()
        h.parse("   \n\t\n", 1000L)
        h.parse("  ", 2000L)
        assertEquals(TablereadStage.Empty, h.stage())
        assertEquals(2, h.stats().probes)
        assertEquals(2, h.stats().misses)
    }

    @Test
    fun `degraded ragged widths counts as hit not miss`() {
        val h = host()
        h.parse("a|b|c\nd|e\nf|g|h", 1000L)
        val snap = h.stats().snapshot()
        assertEquals(1, snap.probes)
        assertEquals(0, snap.misses)
        assertTrue((h.state() as TablereadState.Degraded).shortestLine == 2)
    }

    @Test
    fun `mixed batch tally matches probes hits misses`() {
        val h = host()
        h.parse("a|b\nc|d\ne|f", 1000L)
        h.parse("整段没有分隔符的文字", 2000L)
        h.parse("   \n\t\n", 3000L)
        val snap = h.stats().snapshot()
        assertEquals(3, snap.probes)
        assertEquals(2, snap.misses)
        assertEquals(3, snap.parsedRows)
    }
}
