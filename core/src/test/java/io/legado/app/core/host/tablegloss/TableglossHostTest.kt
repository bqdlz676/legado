package io.legado.app.core.host.tablegloss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** tablegloss 表注落位纯 JVM 单测；断言均为具体值，改坏行为即变红。 */
class TableglossHostTest {

    @Test
    fun `short notes all fit below and land ready`() {
        val h = TableglossHost()
        h.dispatch(
            TableglossEvent.Compile(
                belowLines = 3,
                charsPerLine = 40,
                notes = listOf(GlossInput(1, 10, 2), GlossInput(2, 20, 5)),
                nowMs = 1000L,
            ),
        )
        assertEquals(TableglossStage.Ready, h.stage)
        assertEquals(2, h.state.entries.size)
        assertTrue(h.state.entries.all { it.placement == GlossPlacement.Below })
        assertEquals(TableglossMark.PLAIN, h.lastMark)
    }

    @Test
    fun `overflowing note routes to side`() {
        val h = TableglossHost()
        h.dispatch(
            TableglossEvent.Compile(
                belowLines = 1,
                charsPerLine = 10,
                notes = listOf(GlossInput(1, 50, 3)),
                nowMs = 1000L,
            ),
        )
        val note = h.state.entries.first()
        assertEquals(5, note.neededLines)
        assertEquals(GlossPlacement.Side, note.placement)
        assertEquals(TableglossStage.Degraded, h.stage)
        assertEquals(TableglossMark.SIDE, h.lastMark)
    }

    @Test
    fun `order numbering stays input order when some side`() {
        val h = TableglossHost()
        h.dispatch(
            TableglossEvent.Compile(
                belowLines = 1,
                charsPerLine = 4,
                notes = listOf(
                    GlossInput(1, 4, 1),
                    GlossInput(2, 12, 2),
                    GlossInput(3, 4, 3),
                ),
                nowMs = 1000L,
            ),
        )
        assertEquals(listOf(1, 2, 3), h.state.entries.map { it.orderNo })
        assertEquals(GlossPlacement.Below, h.state.entries[0].placement)
        assertEquals(GlossPlacement.Side, h.state.entries[1].placement)
        assertEquals(GlossPlacement.Below, h.state.entries[2].placement)
    }

    @Test
    fun `needed lines rounds up`() {
        val h = TableglossHost()
        h.dispatch(
            TableglossEvent.Compile(
                belowLines = 5,
                charsPerLine = 4,
                notes = listOf(GlossInput(1, 7, 1)),
                nowMs = 1000L,
            ),
        )
        assertEquals(2, h.state.entries.first().neededLines)
    }

    @Test
    fun `zero length note needs zero lines and stays below`() {
        val h = TableglossHost()
        h.dispatch(
            TableglossEvent.Compile(
                belowLines = 0,
                charsPerLine = 10,
                notes = listOf(GlossInput(1, 0, 1)),
                nowMs = 1000L,
            ),
        )
        val note = h.state.entries.first()
        assertEquals(0, note.neededLines)
        assertEquals(GlossPlacement.Below, note.placement)
    }

    @Test
    fun `needed lines exactly equal remaining below stays below`() {
        val h = TableglossHost()
        h.dispatch(
            TableglossEvent.Compile(
                belowLines = 2,
                charsPerLine = 4,
                notes = listOf(GlossInput(1, 8, 1)),
                nowMs = 1000L,
            ),
        )
        assertEquals(GlossPlacement.Below, h.state.entries.first().placement)
        assertEquals(TableglossStage.Ready, h.stage)
    }

    @Test
    fun `one line over routes side`() {
        val h = TableglossHost()
        h.dispatch(
            TableglossEvent.Compile(
                belowLines = 2,
                charsPerLine = 4,
                notes = listOf(GlossInput(1, 9, 1)),
                nowMs = 1000L,
            ),
        )
        assertEquals(3, h.state.entries.first().neededLines)
        assertEquals(GlossPlacement.Side, h.state.entries.first().placement)
    }

    @Test
    fun `mixed below and side degrades`() {
        val h = TableglossHost()
        h.dispatch(
            TableglossEvent.Compile(
                belowLines = 1,
                charsPerLine = 4,
                notes = listOf(GlossInput(1, 4, 1), GlossInput(2, 8, 2)),
                nowMs = 1000L,
            ),
        )
        assertEquals(TableglossStage.Degraded, h.stage)
        assertEquals(TableglossMark.DEGRADED, h.lastMark)
        assertEquals(1, h.stats.belowCount)
        assertEquals(1, h.stats.sideCount)
    }

    @Test
    fun `empty notes list lands empty`() {
        val h = TableglossHost()
        h.dispatch(
            TableglossEvent.Compile(belowLines = 3, charsPerLine = 10, notes = emptyList(), nowMs = 1000L),
        )
        assertEquals(TableglossStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
    }

    @Test
    fun `negative below lines fails`() {
        val h = TableglossHost()
        h.dispatch(
            TableglossEvent.Compile(-1, 10, listOf(GlossInput(1, 4, 1)), 1000L),
        )
        assertEquals(TableglossStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `non positive chars per line fails`() {
        val h = TableglossHost()
        h.dispatch(
            TableglossEvent.Compile(3, 0, listOf(GlossInput(1, 4, 1)), 1000L),
        )
        assertEquals(TableglossStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative text length fails`() {
        val h = TableglossHost()
        h.dispatch(
            TableglossEvent.Compile(3, 10, listOf(GlossInput(1, -1, 1)), 1000L),
        )
        assertEquals(TableglossStage.Failed, h.stage)
    }

    @Test
    fun `reset returns to empty`() {
        val h = TableglossHost()
        h.dispatch(
            TableglossEvent.Compile(3, 10, listOf(GlossInput(1, 4, 1)), 1000L),
        )
        h.dispatch(TableglossEvent.Reset)
        assertEquals(TableglossStage.Empty, h.stage)
        assertTrue(h.state.entries.isEmpty())
        assertEquals(0L, h.state.nowMs)
    }

    @Test
    fun `rejected after failed stage keeps counting rejections`() {
        val h = TableglossHost()
        h.dispatch(TableglossEvent.Compile(-1, 10, listOf(GlossInput(1, 4, 1)), 1000L))
        h.dispatch(TableglossEvent.Compile(3, 10, listOf(GlossInput(2, 4, 1)), 1000L))
        assertEquals(TableglossStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(TableglossMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot records below and side counters`() {
        val h = TableglossHost()
        h.dispatch(
            TableglossEvent.Compile(1, 4, listOf(GlossInput(1, 4, 1), GlossInput(2, 8, 2)), 1000L),
        )
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["belowCount"])
        assertEquals(1, snap["sideCount"])
        assertTrue(TableglossStats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `reset retains accumulated below side success counters`() {
        val h = TableglossHost()
        h.dispatch(
            TableglossEvent.Compile(1, 4, listOf(GlossInput(1, 4, 1), GlossInput(2, 8, 2)), 1000L),
        )
        h.dispatch(TableglossEvent.Reset)
        assertEquals(TableglossStage.Empty, h.stage)
        assertEquals(1, h.stats.eventTotal)
        assertEquals(1, h.stats.belowCount)
        assertEquals(1, h.stats.sideCount)
        assertEquals(1, h.stats.successCount)
    }

    @Test
    fun `failed stage rejected compile does not grow success`() {
        val h = TableglossHost()
        h.dispatch(TableglossEvent.Compile(-1, 10, listOf(GlossInput(1, 4, 1)), 1000L))
        h.dispatch(TableglossEvent.Compile(3, 10, listOf(GlossInput(2, 4, 1)), 1000L))
        assertEquals(2, h.stats.rejectedCount)
        assertEquals(0, h.stats.successCount)
    }

    @Test
    fun `empty notes counts success without below side`() {
        val h = TableglossHost()
        h.dispatch(TableglossEvent.Compile(3, 10, emptyList(), 1000L))
        assertEquals(1, h.stats.successCount)
        assertEquals(0, h.stats.belowCount)
        assertEquals(0, h.stats.sideCount)
    }

    @Test
    fun `mixed batch tally matches compiled notes`() {
        val h = TableglossHost()
        h.dispatch(
            TableglossEvent.Compile(1, 4, listOf(GlossInput(1, 4, 1), GlossInput(2, 8, 2)), 1000L),
        )
        h.dispatch(
            TableglossEvent.Compile(5, 4, listOf(GlossInput(3, 4, 3)), 2000L),
        )
        assertEquals(2, h.stats.eventTotal)
        // 依同件多数用例口径：落位逐条独立判定 neededLines<=belowLines 为 Below（mixed below and side / order numbering 兄弟用例同向）；首条注文 len8 需 2 行超出 1 行落 Side，Below 计 2。
        assertEquals(2, h.stats.belowCount)
        assertEquals(1, h.stats.sideCount)
        assertEquals(2, h.stats.successCount)
    }
}
