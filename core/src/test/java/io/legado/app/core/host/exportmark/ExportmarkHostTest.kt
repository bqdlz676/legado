package io.legado.app.core.host.exportmark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 划线装配单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 框架仅用 org.junit 4，未引入内置测试断言库。
 */
class ExportmarkHostTest {

    private fun host() = ExportmarkHost()

    private fun entry(
        bookId: String = "b1",
        chapter: Int = 0,
        start: Int = 10,
        end: Int = 20,
        text: String = "原文",
        note: String = "",
    ) = MarkEntry(
        bookId = bookId,
        chapterIndex = chapter,
        start = start,
        end = end,
        text = text,
        note = note,
    )

    @Test
    fun `groups entries by chapter and sorts within group by start ascending`() {
        val h = host()
        h.dispatch(MarkEvent.Load(listOf(
            entry(chapter = 1, start = 30, end = 39, text = "乙"),
            entry(chapter = 1, start = 12, end = 19, text = "甲"),
            entry(chapter = 1, start = 12, end = 15, text = "甲次"),
        )))
        val group = h.state.groups.single()
        assertEquals(1, group.chapterIndex)
        assertEquals(12, group.entries[0].start)
        assertEquals(15, group.entries[0].end)
        assertEquals(12, group.entries[1].start)
        assertEquals(19, group.entries[1].end)
        assertEquals(30, group.entries[2].start)
    }

    @Test
    fun `groups are ordered by chapter index ascending`() {
        val h = host()
        h.dispatch(MarkEvent.Load(listOf(
            entry(chapter = 4, start = 1, end = 2, text = "四"),
            entry(chapter = 0, start = 1, end = 2, text = "零"),
            entry(chapter = 2, start = 1, end = 2, text = "二"),
        )))
        assertEquals(listOf(0, 2, 4), h.state.groups.map { it.chapterIndex })
    }

    @Test
    fun `line carries locator and excerpt in bracket format`() {
        val h = host()
        h.dispatch(MarkEvent.Load(listOf(entry(chapter = 3, start = 120, end = 135, text = "段落"))))
        assertEquals("[3@120-135] 段落", h.lines().single())
    }

    @Test
    fun `non empty note is appended after dash separator`() {
        val h = host()
        h.dispatch(MarkEvent.Load(listOf(entry(chapter = 1, start = 5, end = 9, text = "句子", note = "批注"))))
        assertEquals("[1@5-9] 句子——批注", h.lines().single())
    }

    @Test
    fun `empty note produces no note suffix`() {
        val h = host()
        h.dispatch(MarkEvent.Load(listOf(entry(text = "无注"))))
        assertEquals("[0@10-20] 无注", h.lines().single())
    }

    @Test
    fun `duplicate key keeps first occurrence and counts one dedup`() {
        val h = host()
        h.dispatch(MarkEvent.Load(listOf(
            entry(start = 10, end = 20, text = "先到"),
            entry(start = 10, end = 20, text = "后到"),
        )))
        assertEquals(1, h.state.total)
        assertEquals("先到", h.state.groups.single().entries.single().text)
        assertEquals(1, h.stats.snapshot().deduped)
    }

    @Test
    fun `negative offsets are clamped to zero and stage is degraded`() {
        val h = host()
        h.dispatch(MarkEvent.Load(listOf(entry(start = -4, end = -1, text = "负偏移"))))
        val kept = h.state.groups.single().entries.single()
        assertEquals(0, kept.start)
        assertEquals(0, kept.end)
        assertEquals(MarkStage.Degraded, h.stage)
        assertEquals(MarkVerdict.REPAIRED, h.lastMark)
    }

    @Test
    fun `start beyond end is swapped into order`() {
        val h = host()
        h.dispatch(MarkEvent.Load(listOf(entry(start = 40, end = 18, text = "倒置"))))
        val kept = h.state.groups.single().entries.single()
        assertEquals(18, kept.start)
        assertEquals(40, kept.end)
    }

    @Test
    fun `negative chapter index is clamped to zero`() {
        val h = host()
        h.dispatch(MarkEvent.Load(listOf(entry(chapter = -2, start = 3, end = 8, text = "负章"))))
        assertEquals(0, h.state.groups.single().chapterIndex)
    }

    @Test
    fun `empty load lands in empty stage`() {
        val h = host()
        h.dispatch(MarkEvent.Load(emptyList()))
        assertEquals(MarkStage.Empty, h.stage)
        assertEquals(0, h.state.total)
        assertTrue(h.state.groups.isEmpty())
    }

    @Test
    fun `data missing lands in failed stage with reason`() {
        val h = host()
        h.dispatch(MarkEvent.DataMissing("磁盘不可读"))
        assertEquals(MarkStage.Failed, h.stage)
        assertEquals("磁盘不可读", h.reason)
        assertEquals(0, h.state.total)
    }

    @Test
    fun `reset clears assembled result back to empty`() {
        val h = host()
        h.dispatch(MarkEvent.Load(listOf(entry(text = "存留"))))
        h.dispatch(MarkEvent.Reset)
        assertEquals(MarkStage.Empty, h.stage)
        assertEquals(0, h.state.total)
        assertTrue(h.lines().isEmpty())
    }

    @Test
    fun `stats counters bump independently and snapshot stays immutable`() {
        var s = ExportmarkStats.Empty
        s = s.bumpEvent(2).bumpLoaded(3).bumpKept(2).bumpDeduped(1).bumpRepaired(1).bumpEmitted(2)
        val snap = s.snapshot()
        assertEquals(2, snap.eventTotal)
        assertEquals(3, snap.loaded)
        assertEquals(2, snap.kept)
        assertEquals(1, snap.deduped)
        assertEquals(1, snap.repaired)
        assertEquals(2, snap.emitted)
        s = s.bumpEmitted(5)
        assertEquals(2, snap.emitted)
        assertEquals(7, s.snapshot().emitted)
    }

    @Test
    fun `lines emit one row per kept entry`() {
        val h = host()
        h.dispatch(MarkEvent.Load(listOf(
            entry(chapter = 0, start = 1, end = 2, text = "一"),
            entry(chapter = 0, start = 5, end = 6, text = "二"),
            entry(chapter = 1, start = 0, end = 3, text = "三"),
        )))
        assertEquals(3, h.lines().size)
        assertEquals(3, h.stats.snapshot().emitted)
    }

    @Test
    fun `mixed repair and duplicate both recorded under degraded`() {
        val h = host()
        h.dispatch(MarkEvent.Load(listOf(
            entry(start = -1, end = 4, text = "修复"),
            entry(start = -1, end = 4, text = "重复"),
        )))
        assertEquals(1, h.state.total)
        // 两条 start=-1 各自钳到 0，各计一次修复 → repaired=2；去重按 bookId#章#start#end，文本不参与
        assertEquals(2, h.stats.snapshot().repaired)
        assertEquals(1, h.stats.snapshot().deduped)
        assertEquals(MarkStage.Degraded, h.stage)
    }

    @Test
    fun `规整条目进就绪态空原因回落占位复位保留统计`() {
        val h = host()
        h.dispatch(MarkEvent.Load(listOf(entry(chapter = 2, start = 5, end = 8, text = "齐整"))))
        assertEquals(MarkStage.Ready, h.stage)
        assertEquals(MarkVerdict.PLAIN, h.lastMark)
        h.dispatch(MarkEvent.DataMissing(""))
        assertEquals("source-missing", h.reason)
        h.dispatch(MarkEvent.Reset)
        assertEquals(3, h.stats.snapshot().eventTotal)
        assertEquals(1, h.stats.snapshot().kept)
        assertEquals(MarkStage.Empty, h.stage)
    }

    @Test
    fun `去重键与定位串口径及统计合并`() {
        val e = entry(bookId = "b9", chapter = 3, start = 12, end = 18)
        assertEquals("b9#3#12#18", markKey(e))
        assertEquals("3@12-18", locatorOf(e))
        val a = ExportmarkStats.Empty.bumpLoaded(2).bumpKept(1)
        val b = ExportmarkStats.Empty.bumpLoaded(3).bumpKept(2).bumpDeduped(1)
        val merged = a.merge(b)
        assertEquals(5, merged.loaded)
        assertEquals(3, merged.kept)
        assertEquals(1, merged.deduped)
    }
}
