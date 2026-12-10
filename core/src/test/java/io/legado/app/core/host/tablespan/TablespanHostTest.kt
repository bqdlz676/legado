package io.legado.app.core.host.tablespan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** tablespan 合并展开纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class TablespanHostTest {

    @Test
    fun `single one by one occupies one cell`() {
        val h = TablespanHost()
        h.dispatch(TablespanEvent.Expand(1, 1, listOf(SpanInput(0, 0, 1, 1, "甲")), 1000L))
        val grid = h.state.grids.first()
        assertEquals(1, grid.cells.size)
        assertEquals(PlacedCell(0, 0, "甲"), grid.cells.first())
        assertEquals(TablespanStage.Ready, h.stage)
    }

    @Test
    fun `horizontal span occupies three cells`() {
        val h = TablespanHost()
        h.dispatch(TablespanEvent.Expand(1, 3, listOf(SpanInput(0, 0, 1, 3, "甲")), 1000L))
        val grid = h.state.grids.first()
        assertEquals(3, grid.cells.size)
        assertTrue(grid.cells.all { it.label == "甲" })
    }

    @Test
    fun `vertical span occupies two cells`() {
        val h = TablespanHost()
        h.dispatch(TablespanEvent.Expand(2, 1, listOf(SpanInput(0, 0, 2, 1, "乙")), 1000L))
        val grid = h.state.grids.first()
        assertEquals(2, grid.cells.size)
        assertEquals(listOf(0, 1), grid.cells.map { it.row })
    }

    @Test
    fun `two by two block occupies four cells`() {
        val h = TablespanHost()
        h.dispatch(TablespanEvent.Expand(2, 2, listOf(SpanInput(0, 0, 2, 2, "丙")), 1000L))
        assertEquals(4, h.state.grids.first().cells.size)
    }

    @Test
    fun `disjoint spans no conflict ready`() {
        val h = TablespanHost()
        h.dispatch(
            TablespanEvent.Expand(
                2, 2,
                listOf(SpanInput(0, 0, 1, 1, "甲"), SpanInput(1, 1, 1, 1, "乙")),
                1000L,
            ),
        )
        val grid = h.state.grids.first()
        assertEquals(2, grid.cells.size)
        assertTrue(grid.conflicts.isEmpty())
        assertEquals(TablespanStage.Ready, h.stage)
    }

    @Test
    fun `overlap records conflict and degrades`() {
        val h = TablespanHost()
        h.dispatch(
            TablespanEvent.Expand(
                2, 2,
                listOf(SpanInput(0, 0, 1, 2, "甲"), SpanInput(0, 1, 1, 1, "乙")),
                1000L,
            ),
        )
        val grid = h.state.grids.first()
        assertEquals(1, grid.conflicts.size)
        assertEquals(TablespanStage.Degraded, h.stage)
        assertEquals(TablespanMark.CONFLICT, h.lastMark)
        assertEquals(1, h.stats.conflictCount)
    }

    @Test
    fun `span beyond rows fails`() {
        val h = TablespanHost()
        h.dispatch(TablespanEvent.Expand(1, 1, listOf(SpanInput(0, 0, 2, 1, "甲")), 1000L))
        assertEquals(TablespanStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `zero row span fails`() {
        val h = TablespanHost()
        h.dispatch(TablespanEvent.Expand(2, 2, listOf(SpanInput(0, 0, 0, 1, "甲")), 1000L))
        assertEquals(TablespanStage.Failed, h.stage)
    }

    @Test
    fun `zero grid rows fails`() {
        val h = TablespanHost()
        h.dispatch(TablespanEvent.Expand(0, 2, emptyList(), 1000L))
        assertEquals(TablespanStage.Failed, h.stage)
    }

    @Test
    fun `empty spans land empty`() {
        val h = TablespanHost()
        h.dispatch(TablespanEvent.Expand(2, 2, emptyList(), 1000L))
        assertEquals(TablespanStage.Empty, h.stage)
        assertTrue(h.state.grids.isEmpty())
    }

    @Test
    fun `conflict coordinates and labels captured`() {
        val h = TablespanHost()
        h.dispatch(
            TablespanEvent.Expand(
                2, 2,
                listOf(SpanInput(0, 0, 1, 2, "甲"), SpanInput(0, 1, 1, 1, "乙")),
                1000L,
            ),
        )
        val conflict = h.state.grids.first().conflicts.first()
        assertEquals(0, conflict.row)
        assertEquals(1, conflict.col)
        assertEquals("甲", conflict.firstLabel)
        assertEquals("乙", conflict.secondLabel)
    }

    @Test
    fun `disjoint labels both present in cells`() {
        val h = TablespanHost()
        h.dispatch(
            TablespanEvent.Expand(
                2, 2,
                listOf(SpanInput(0, 0, 1, 1, "甲"), SpanInput(1, 1, 1, 1, "乙")),
                1000L,
            ),
        )
        val labels = h.state.grids.first().cells.map { it.label }.toSet()
        assertTrue(labels.contains("甲"))
        assertTrue(labels.contains("乙"))
    }

    @Test
    fun `same label overlap is not conflict`() {
        val h = TablespanHost()
        h.dispatch(
            TablespanEvent.Expand(
                1, 2,
                listOf(SpanInput(0, 0, 1, 2, "甲"), SpanInput(0, 1, 1, 1, "甲")),
                1000L,
            ),
        )
        val grid = h.state.grids.first()
        assertTrue(grid.conflicts.isEmpty())
        assertEquals(2, grid.cells.size)
        assertEquals(TablespanStage.Ready, h.stage)
    }

    @Test
    fun `reset returns to empty`() {
        val h = TablespanHost()
        h.dispatch(TablespanEvent.Expand(2, 2, listOf(SpanInput(0, 0, 2, 2, "丙")), 1000L))
        h.dispatch(TablespanEvent.Reset)
        assertEquals(TablespanStage.Empty, h.stage)
        assertTrue(h.state.grids.isEmpty())
        assertEquals(0L, h.state.nowMs)
    }

    @Test
    fun `rejected after failed stage keeps counting rejections`() {
        val h = TablespanHost()
        h.dispatch(TablespanEvent.Expand(1, 1, listOf(SpanInput(0, 0, 2, 1, "甲")), 1000L))
        h.dispatch(TablespanEvent.Expand(2, 2, listOf(SpanInput(0, 0, 1, 1, "乙")), 1000L))
        assertEquals(TablespanStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(TablespanMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot records placed and conflict counters`() {
        val h = TablespanHost()
        h.dispatch(
            TablespanEvent.Expand(
                2, 2,
                listOf(SpanInput(0, 0, 1, 2, "甲"), SpanInput(0, 1, 1, 1, "乙")),
                1000L,
            ),
        )
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(2, snap["placedCount"])
        assertEquals(1, snap["conflictCount"])
        assertTrue(TablespanStats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `reset retains accumulated placed conflict success counters`() {
        val h = TablespanHost()
        h.dispatch(
            TablespanEvent.Expand(
                2, 2,
                listOf(SpanInput(0, 0, 1, 2, "甲"), SpanInput(0, 1, 1, 1, "乙")),
                1000L,
            ),
        )
        h.dispatch(TablespanEvent.Reset)
        assertEquals(TablespanStage.Empty, h.stage)
        // eventTotal 每条事件 +1（含 Reset），Expand 与 Reset 共 2；计数复位不清。
        assertEquals(2, h.stats.eventTotal)
        assertEquals(2, h.stats.placedCount)
        assertEquals(1, h.stats.conflictCount)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `failed stage rejected expand does not grow success`() {
        val h = TablespanHost()
        h.dispatch(TablespanEvent.Expand(1, 1, listOf(SpanInput(0, 0, 2, 1, "甲")), 1000L))
        h.dispatch(TablespanEvent.Expand(2, 2, listOf(SpanInput(0, 0, 1, 1, "乙")), 1000L))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `empty spans counts success without placed conflict`() {
        val h = TablespanHost()
        h.dispatch(TablespanEvent.Expand(2, 2, emptyList(), 1000L))
        assertEquals(1, h.stats.successCount)
        assertEquals(0, h.stats.placedCount)
        assertEquals(0, h.stats.conflictCount)
    }

    @Test
    fun `mixed batch tally matches expands`() {
        val h = TablespanHost()
        h.dispatch(
            TablespanEvent.Expand(
                2, 2,
                listOf(SpanInput(0, 0, 1, 2, "甲"), SpanInput(0, 1, 1, 1, "乙")),
                1000L,
            ),
        )
        h.dispatch(
            TablespanEvent.Expand(
                2, 2,
                listOf(SpanInput(0, 0, 1, 1, "甲"), SpanInput(1, 1, 1, 1, "乙")),
                2000L,
            ),
        )
        assertEquals(2, h.stats.eventTotal)
        assertEquals(4, h.stats.placedCount)
        assertEquals(1, h.stats.conflictCount)
        assertEquals(2, h.stats.successCount)
    }
}
