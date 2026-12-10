package io.legado.app.core.host.exportrange

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 范围计算单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 框架仅用 org.junit 4，未引入内置测试断言库。
 */
class ExportrangeHostTest {

    private fun host() = ExportrangeHost()

    private fun entry(
        bookId: String = "b1",
        chapter: Int = 0,
        start: Int = 10,
        end: Int = 20,
        text: String = "摘录",
    ) = RangeEntry(bookId = bookId, chapterIndex = chapter, start = start, end = end, text = text)

    private fun resolve(
        h: ExportrangeHost,
        entries: List<RangeEntry>,
        from: Int,
        to: Int,
        selectedOnly: Boolean = false,
        selectedKeys: Set<String> = emptySet(),
    ) = h.dispatch(RangeEvent.Resolve(entries, from, to, selectedOnly, selectedKeys))

    @Test
    fun `filter keeps chapters within inclusive bounds`() {
        val h = host()
        val entries = listOf(
            entry(chapter = 0),
            entry(chapter = 2),
            entry(chapter = 4),
        )
        resolve(h, entries, 1, 3)
        assertEquals(1, h.result.count)
        assertEquals(2, h.result.first.chapterIndex)
    }

    @Test
    fun `chapters outside bounds are excluded`() {
        val h = host()
        val entries = listOf(entry(chapter = -5), entry(chapter = 7), entry(chapter = 9))
        resolve(h, entries, 0, 6)
        assertEquals(0, h.result.count)
        assertEquals(RangeStage.Empty, h.stage)
    }

    @Test
    fun `inverted range swaps bounds and reports degraded`() {
        val h = host()
        val entries = listOf(entry(chapter = 2), entry(chapter = 3))
        resolve(h, entries, 5, 1)
        assertEquals(1, h.result.fromChapter)
        assertEquals(5, h.result.toChapter)
        assertEquals(2, h.result.count)
        assertEquals(RangeStage.Degraded, h.stage)
        assertEquals(RangeVerdict.SWAPPED, h.lastMark)
        assertEquals(1, h.stats.snapshot().swapped)
    }

    @Test
    fun `first anchor carries locator string`() {
        val h = host()
        resolve(h, listOf(entry(chapter = 1, start = 40, end = 55, text = "首条")), 0, 2)
        assertEquals("1@40-55", h.result.first.locator)
        assertEquals(40, h.result.first.start)
    }

    @Test
    fun `last anchor carries locator string`() {
        val h = host()
        resolve(h, listOf(
            entry(chapter = 1, start = 1, end = 2),
            entry(chapter = 2, start = 30, end = 41),
        ), 0, 2)
        assertEquals("2@30-41", h.result.last.locator)
        assertEquals(41, h.result.last.end)
    }

    @Test
    fun `selectedOnly intersects selected keys`() {
        val h = host()
        val a = entry(chapter = 0, start = 1, end = 2)
        val b = entry(chapter = 0, start = 5, end = 6)
        val keys = setOf(rangeKey(a))
        resolve(h, listOf(a, b), 0, 2, selectedOnly = true, selectedKeys = keys)
        assertEquals(1, h.result.count)
        assertEquals("0@1-2", h.result.first.locator)
        assertEquals(1, h.stats.snapshot().selectedMatched)
    }

    @Test
    fun `selectedOnly off keeps every in range entry`() {
        val h = host()
        val entries = listOf(entry(chapter = 0, start = 1, end = 2), entry(chapter = 1, start = 5, end = 6))
        resolve(h, entries, 0, 1, selectedOnly = false, selectedKeys = emptySet())
        assertEquals(2, h.result.count)
        assertEquals(0, h.stats.snapshot().selectedMatched)
    }

    @Test
    fun `empty hit uses zero sentinel anchors without null`() {
        val h = host()
        resolve(h, listOf(entry(chapter = 9)), 3, 6)
        assertEquals(0, h.result.count)
        assertEquals("", h.result.first.locator)
        assertEquals("", h.result.last.locator)
        assertEquals(RangeStage.Empty, h.stage)
        assertEquals(1, h.stats.snapshot().emptyHit)
    }

    @Test
    fun `negative request chapter clamps to zero`() {
        val h = host()
        resolve(h, listOf(entry(chapter = 0)), -4, -1)
        assertEquals(0, h.result.fromChapter)
        assertEquals(0, h.result.toChapter)
    }

    @Test
    fun `matched entries sort by chapter then start then end`() {
        val h = host()
        val entries = listOf(
            entry(chapter = 2, start = 9, end = 10),
            entry(chapter = 0, start = 30, end = 31),
            entry(chapter = 0, start = 12, end = 14),
        )
        resolve(h, entries, 0, 2)
        assertEquals(3, h.result.count)
        assertEquals("0@12-14", h.result.first.locator)
        assertEquals("2@9-10", h.result.last.locator)
    }

    @Test
    fun `data missing lands in failed stage with reason`() {
        val h = host()
        h.dispatch(RangeEvent.DataMissing("条目库不可读"))
        assertEquals(RangeStage.Failed, h.stage)
        assertEquals("条目库不可读", h.reason)
        assertEquals(0, h.result.count)
    }

    @Test
    fun `reset clears result back to empty sentinel`() {
        val h = host()
        resolve(h, listOf(entry(chapter = 1)), 0, 2)
        h.dispatch(RangeEvent.Reset)
        assertEquals(RangeStage.Empty, h.stage)
        assertEquals(0, h.result.count)
        assertTrue(h.result.first.locator.isEmpty())
    }

    @Test
    fun `stats counters bump independently and snapshot stays immutable`() {
        var s = ExportrangeStats.Empty
        s = s.bumpEvent(2).bumpMatched(3).bumpSwapped(1).bumpEmptyHit(1).bumpSelectedMatched(2)
        val snap = s.snapshot()
        assertEquals(2, snap.eventTotal)
        assertEquals(3, snap.matched)
        assertEquals(1, snap.swapped)
        assertEquals(1, snap.emptyHit)
        assertEquals(2, snap.selectedMatched)
        s = s.bumpMatched(4)
        assertEquals(3, snap.matched)
        assertEquals(7, s.snapshot().matched)
    }

    @Test
    fun `ready stage when range plain and matched`() {
        val h = host()
        resolve(h, listOf(entry(chapter = 1), entry(chapter = 2)), 1, 2)
        assertEquals(RangeStage.Ready, h.stage)
        assertEquals(RangeVerdict.PLAIN, h.lastMark)
    }

    @Test
    fun `空原因回落占位且复位保留累计统计`() {
        val h = host()
        resolve(h, listOf(entry(chapter = 1)), 0, 2)
        h.dispatch(RangeEvent.DataMissing(""))
        assertEquals("source-missing", h.reason)
        h.dispatch(RangeEvent.Reset)
        assertEquals(3, h.stats.snapshot().eventTotal)
        assertEquals(1, h.stats.snapshot().matched)
        assertEquals(RangeStage.Empty, h.stage)
    }

    @Test
    fun `勾选键与定位串口径及统计合并`() {
        val e = entry(bookId = "b7", chapter = 3, start = 12, end = 18)
        assertEquals("b7#3#12#18", rangeKey(e))
        assertEquals("3@12-18", anchorLocator(e))
        val a = ExportrangeStats.Empty.bumpMatched(2).bumpEmptyHit(1)
        val b = ExportrangeStats.Empty.bumpMatched(3).bumpSwapped(1)
        val merged = a.merge(b)
        assertEquals(5, merged.matched)
        assertEquals(1, merged.emptyHit)
        assertEquals(1, merged.swapped)
    }
}
