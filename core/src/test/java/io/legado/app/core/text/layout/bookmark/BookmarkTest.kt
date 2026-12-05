package io.legado.app.core.text.layout.bookmark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书签表增改 / 改名 / 排序 / 删除撤销 / 统计单测。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。每条用例标注「改坏哪条规则会让它红」。
 */
class BookmarkTest {

    private fun mark(
        id: String,
        chapter: Int = 0,
        offset: Int = 0,
        title: String = "书签",
        seq: Long = 1L,
    ): Mark = Mark.of(id, chapter, offset, title, seq)

    /** ① chapterIndex <0 判 invalid：负章序是占位，upsert 跳过、不入表。 */
    @Test
    fun `negative chapterIndex is invalid and skipped by upsert`() {
        val stats = BookmarkStats()
        val bad = Mark.of("x", -1, 0, "标题", 1L)

        val result = Upsert.upsert(emptyList(), bad, stats = stats)

        assertTrue(result.invalid)
        assertEquals(0, result.list.size)
        assertEquals(1, stats.snapshot().invalidCount)
    }

    /** ② charOffset <0 钳 0 标 clamped：偏移不可信，位置仍归属章首。 */
    @Test
    fun `negative charOffset clamps to zero and marks clamped`() {
        val stats = BookmarkStats()
        val mark = Mark.of("x", 0, -5, "标题", 1L)

        assertEquals(0, mark.charOffset)
        assertTrue(mark.clamped)

        val result = Upsert.upsert(emptyList(), mark, stats = stats)
        assertFalse(result.invalid)
        assertEquals(1, stats.snapshot().clampedCount)
    }

    /** ③ 空 title 自动命名标 autoTitled；超 30 字截断标 titleTrimmed。 */
    @Test
    fun `blank title autoTitled and overlong title titleTrimmed`() {
        val auto = Mark.of("a", 2, 0, "  ", 1L)
        assertTrue(auto.autoTitled)
        assertEquals("第 3 章", auto.title)

        val long = "测".repeat(31)
        val trimmed = Mark.of("b", 0, 0, long, 2L)
        assertTrue(trimmed.titleTrimmed)
        assertEquals(30, trimmed.title.length)
    }

    /** ④ 同位置 upsert 只改 title 标 merged，不新增条目；身份沿用旧条。 */
    @Test
    fun `same spot upsert merges title without adding entry`() {
        val stats = BookmarkStats()
        var list = Upsert.upsert(emptyList(), mark("a", chapter = 1, offset = 10, title = "旧名"), stats = stats).list

        val result = Upsert.upsert(list, Mark.of("b", 1, 10, "新名", 2L), stats = stats)

        assertTrue(result.merged)
        assertFalse(result.added)
        assertEquals(1, result.list.size)
        assertEquals("新名", result.list.first().title)
        assertEquals("a", result.list.first().id)
        assertEquals(1, stats.snapshot().mergedCount)
        assertEquals(1, stats.snapshot().addedCount)
    }

    /** ⑤ 超 cap 丢最早一条标 evicted；被丢条目回带且可数。 */
    @Test
    fun `over cap evicts earliest bookmark`() {
        val stats = BookmarkStats()
        var list = Upsert.upsert(emptyList(), mark("a", 0, 0, seq = 1L), cap = 2, stats = stats).list
        list = Upsert.upsert(list, mark("b", 0, 1, seq = 2L), cap = 2, stats = stats).list

        val result = Upsert.upsert(list, mark("c", 0, 2, seq = 3L), cap = 2, stats = stats)

        assertEquals(2, result.list.size)
        assertEquals(1, result.evicted.size)
        assertEquals("a", result.evicted.first().id)
        assertNull(result.list.firstOrNull { it.id == "a" })
        assertEquals(1, stats.snapshot().evictedCount)
    }

    /** ⑥ cap ≤0 回落 200 标 assumed；effectiveCap 取默认值。 */
    @Test
    fun `nonpositive cap falls back to 200 marked assumed`() {
        val stats = BookmarkStats()

        val result = Upsert.upsert(emptyList(), mark("a"), cap = 0, stats = stats)

        assertTrue(result.assumed)
        assertEquals(Upsert.DEFAULT_CAP, result.effectiveCap)
        assertEquals(200, Upsert.DEFAULT_CAP)
        assertEquals(1, stats.snapshot().assumedCount)
    }

    /** ⑦ rename：不存在标 notFound；空 title 标 emptyTitle 拒改；超长截断标 titleTrimmed；成功标 renamed。 */
    @Test
    fun `rename reports notFound emptyTitle titleTrimmed renamed`() {
        val stats = BookmarkStats()
        val list = Upsert.upsert(emptyList(), mark("a", title = "原名"), stats = stats).list

        val miss = Rename.rename(list, "ghost", "新名", stats)
        assertTrue(miss.notFound)
        assertEquals(1, stats.snapshot().notFoundCount)

        val blank = Rename.rename(list, "a", "  ", stats)
        assertTrue(blank.emptyTitle)
        assertEquals("原名", blank.list.first().title)
        assertEquals(1, stats.snapshot().emptyTitleCount)

        val long = Rename.rename(list, "a", "测".repeat(31), stats)
        assertTrue(long.titleTrimmed)
        assertEquals(30, long.list.first().title.length)
        assertEquals(1, stats.snapshot().titleTrimmedCount)

        val ok = Rename.rename(list, "a", "正式名", stats)
        assertTrue(ok.renamed)
        assertEquals("正式名", ok.list.first().title)
        // 截断改名与干净改名都属改名成功，各记一次 renamed。
        assertEquals(2, stats.snapshot().renamedCount)
    }

    /** ⑧ order 三键稳定排序；moved 条数与输入下标变化一致；同键保持原相对顺序。 */
    @Test
    fun `order sorts by chapter offset seq and reports moved count`() {
        val stats = BookmarkStats()
        val input = listOf(
            mark("A", chapter = 2, offset = 5, seq = 1L),
            mark("B", chapter = 1, offset = 9, seq = 2L),
            mark("C", chapter = 2, offset = 0, seq = 3L),
            mark("D", chapter = 1, offset = 9, seq = 4L),
        )

        val result = Order.order(input, stats)

        assertEquals(listOf("B", "D", "C", "A"), result.list.map { it.id })
        assertEquals(3, result.moved)
        assertEquals(3, stats.snapshot().movedCount)
    }

    /** ⑨ remove 后 undo 按原下标插回标 restored；撤销槽空标 nothingToUndo 返原表。 */
    @Test
    fun `remove then undo restores at recorded index and empty slot reports nothingToUndo`() {
        val stats = BookmarkStats()
        val list = listOf(
            mark("a", chapter = 0, offset = 0),
            mark("b", chapter = 0, offset = 1),
            mark("c", chapter = 0, offset = 2),
        )
        val undo = BookmarkUndo.EMPTY

        val removed = undo.remove(list, "b", stats)
        assertTrue(removed.removed)
        assertTrue(removed.undoable)
        assertEquals(listOf("a", "c"), removed.list.map { it.id })

        val back = undo.undo(removed.list, stats)
        assertTrue(back.restored)
        assertEquals(listOf("a", "b", "c"), back.list.map { it.id })
        assertEquals(1, stats.snapshot().restoredCount)

        val again = undo.undo(back.list, stats)
        assertTrue(again.nothingToUndo)
        assertEquals(1, stats.snapshot().nothingToUndoCount)
    }

    /** ⑩ 合并与淘汰之后，书签数恒 ≤ cap。 */
    @Test
    fun `bookmark count stays within cap after merge and eviction`() {
        val stats = BookmarkStats()
        var list: List<Mark> = emptyList()
        list = Upsert.upsert(list, mark("a", 0, 0, seq = 1L), cap = 2, stats = stats).list
        list = Upsert.upsert(list, mark("b", 0, 1, seq = 2L), cap = 2, stats = stats).list

        // 同位置重复：合并不增条。
        list = Upsert.upsert(list, Mark.of("x", 0, 0, "改题", 3L), cap = 2, stats = stats).list
        assertEquals(2, list.size)

        list = Upsert.upsert(list, mark("c", 0, 2, seq = 4L), cap = 2, stats = stats).list
        list = Upsert.upsert(list, mark("d", 0, 3, seq = 5L), cap = 2, stats = stats).list

        assertTrue(list.size <= 2)
    }

    /** ⑪ 统计与驱动输入逐项对账；全新记账器快照各计数归零。 */
    @Test
    fun `snapshot counters match driven operations and empty stats are zero`() {
        val fresh = BookmarkStats.EMPTY.snapshot()
        assertEquals(0, fresh.bookmarkCount)
        assertEquals(0.0, fresh.averagePerChapter, 1e-9)
        assertEquals(0, fresh.longestTitleLength)
        assertEquals(0, fresh.invalidCount)
        assertEquals(0, fresh.clampedCount)
        assertEquals(0, fresh.autoTitledCount)
        assertEquals(0, fresh.titleTrimmedCount)
        assertEquals(0, fresh.evictedCount)
        assertEquals(0, fresh.assumedCount)
        assertEquals(0, fresh.notFoundCount)
        assertEquals(0, fresh.emptyTitleCount)
        assertEquals(0, fresh.movedCount)
        assertEquals(0, fresh.nothingToUndoCount)

        val stats = BookmarkStats()
        var list = Upsert.upsert(emptyList(), mark("a", chapter = 1, offset = 0, title = "甲", seq = 1L), stats = stats).list
        list = Upsert.upsert(list, mark("b", chapter = 1, offset = 4, title = "乙", seq = 2L), stats = stats).list
        list = Upsert.upsert(list, Mark.of("x", 1, 0, "丙", 3L), stats = stats).list
        list = Rename.rename(list, "a", "甲改", stats).list
        Order.order(list, stats)

        val undo = BookmarkUndo.EMPTY
        val removed = undo.remove(list, "b", stats)
        undo.undo(removed.list, stats)

        val snap = stats.snapshot()
        assertEquals(2, snap.bookmarkCount)
        assertEquals(2, snap.addedCount)
        assertEquals(1, snap.mergedCount)
        assertEquals(1, snap.renamedCount)
        assertEquals(1, snap.undoableCount)
        assertEquals(1, snap.restoredCount)
        assertEquals(2.0, snap.averagePerChapter, 1e-9)
        assertEquals(2, snap.longestTitleLength)
    }
}
