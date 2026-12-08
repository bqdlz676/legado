package io.legado.app.core.host.notepanel2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 面板装配单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class NotePanel2HostTest {

    private fun entry(id: String, chapter: Int = 0, offset: Int = 0, text: String = ""): Panel2Entry =
        Panel2Entry(id, chapter, offset, text)

    private fun hostWith(vararg items: Panel2Entry): NotePanel2Host {
        val h = NotePanel2Host()
        h.dispatch(Panel2Event.DataReady(items.toList()))
        return h
    }

    private fun readyGroups(h: NotePanel2Host): List<Panel2Group> = when (val s = h.state) {
        is Panel2State.Ready -> s.groups
        is Panel2State.Degraded -> s.groups
        is Panel2State.Empty -> emptyList()
        is Panel2State.Failed -> emptyList()
    }

    @Test
    fun `groups ordered by chapter asc`() {
        val h = hostWith(
            entry("a", 1, 0),
            entry("b", 0, 0),
            entry("c", 1, 3),
        )
        val groups = readyGroups(h)
        assertEquals(listOf(0, 1), groups.map { it.chapterIndex })
    }

    @Test
    fun `within group sorted by offset asc`() {
        val h = hostWith(
            entry("a", 0, 9),
            entry("b", 0, 2),
            entry("c", 0, 5),
        )
        val group = readyGroups(h).first()
        assertEquals(listOf("b", "c", "a"), group.entries.map { it.id })
    }

    @Test
    fun `group count equals entries size`() {
        val h = hostWith(
            entry("a", 0, 1),
            entry("b", 0, 4),
            entry("c", 2, 0),
        )
        for (group in readyGroups(h)) {
            assertEquals(group.entries.size, group.count)
        }
    }

    @Test
    fun `total count sums group counts`() {
        val h = hostWith(
            entry("a", 0, 1),
            entry("b", 0, 4),
            entry("c", 2, 0),
        )
        val total = when (val s = h.state) {
            is Panel2State.Ready -> s.totalCount
            is Panel2State.Degraded -> s.totalCount
            else -> -1
        }
        val groups = readyGroups(h)
        assertEquals(groups.sumOf { it.count }, total)
        assertEquals(3, total)
    }

    @Test
    fun `title derived from chapter index`() {
        val h = hostWith(entry("a", 2, 0))
        assertEquals("第3章", readyGroups(h).first().title)
    }

    @Test
    fun `duplicate id keeps first and counts deduped`() {
        val h = hostWith(
            entry("a", 0, 1, "首条"),
            entry("a", 0, 2, "重复"),
        )
        assertEquals(1, readyGroups(h).first().entries.size)
        assertEquals("首条", readyGroups(h).first().entries.first().text)
        assertEquals(1, h.stats.dedupedCount)
        assertEquals(Panel2Stage.Degraded, h.stage)
    }

    @Test
    fun `negative chapter rejected`() {
        val h = hostWith(
            entry("a", -1, 0),
            entry("b", 0, 0),
        )
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(listOf("b"), readyGroups(h).first().entries.map { it.id })
    }

    @Test
    fun `negative offset rejected`() {
        val h = hostWith(
            entry("a", 0, -5),
            entry("b", 0, 0),
        )
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Panel2Stage.Degraded, h.stage)
    }

    @Test
    fun `empty list yields Empty`() {
        val h = hostWith()
        assertEquals(Panel2Stage.Empty, h.stage)
        assertEquals(Panel2State.Empty(NotePanel2Host.REASON_EMPTY), h.state)
    }

    @Test
    fun `data missing yields Failed with reason`() {
        val h = hostWith(entry("a", 0, 0))
        h.dispatch(Panel2Event.DataMissing("批注源断了"))
        assertEquals(Panel2Stage.Failed, h.stage)
        assertEquals("批注源断了", h.reason)
    }

    @Test
    fun `reset yields Empty`() {
        val h = hostWith(entry("a", 0, 0), entry("b", 1, 0))
        h.dispatch(Panel2Event.Reset)
        assertEquals(Panel2Stage.Empty, h.stage)
        assertTrue(readyGroups(h).isEmpty())
    }

    @Test
    fun `ready event under failed stage marked invalid and snapshot kept`() {
        val h = hostWith(entry("a", 0, 0))
        h.dispatch(Panel2Event.DataMissing("断了"))
        h.dispatch(Panel2Event.DataReady(listOf(entry("b", 0, 0))))
        assertEquals(Panel2Mark.INVALID, h.lastMark)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(Panel2Stage.Failed, h.stage)
    }

    @Test
    fun `unsorted input reordered by chapter then offset`() {
        val h = hostWith(
            entry("a", 2, 7),
            entry("b", 0, 9),
            entry("c", 0, 3),
            entry("d", 2, 1),
        )
        val groups = readyGroups(h)
        assertEquals(listOf(0, 2), groups.map { it.chapterIndex })
        assertEquals(listOf("c", "b"), groups[0].entries.map { it.id })
        assertEquals(listOf("d", "a"), groups[1].entries.map { it.id })
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWith(entry("a", -1, 0), entry("a", 0, 0))
        val snap = h.stats.snapshot()
        // eventTotal 按 dispatch 事件计（NotePanel2Host.kt L47）：本批仅一次 DataReady，共 1，不按条目数计。
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["rejectedCount"])
        assertEquals(1, snap["dedupedCount"])
        assertTrue(NotePanel2Stats.Empty.snapshot().values.all { it == 0 })
    }

    @Test
    fun `snapshot six keys and always zero counters`() {
        val h = hostWith(entry("a", 0, 0))
        assertEquals(6, h.stats.snapshot().size)
        assertEquals(0, h.stats.clampedCount)
        assertEquals(0, h.stats.missingChapterCount)
    }

    @Test
    fun `reset keeps rejected and deduped ledger`() {
        val h = hostWith(entry("a", -1, 0), entry("a", 0, 0))
        h.dispatch(Panel2Event.Reset)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(1, h.stats.dedupedCount)
    }
}
