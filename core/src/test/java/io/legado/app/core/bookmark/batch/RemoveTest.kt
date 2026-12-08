package io.legado.app.core.bookmark.batch

import io.legado.app.core.bookmark.batch.remove.BookmarkRemove
import io.legado.app.core.bookmark.batch.remove.RemoveBookmark
import io.legado.app.core.bookmark.batch.remove.RemoveResult
import io.legado.app.core.bookmark.batch.remove.RemoveSkipReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BookmarkRemove] 批量删除纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：跨书混选按书分组；越界 id 剔除留痕；重复只认首次；
 * 空白 id 留痕；全跳过落 AllSkipped；空选择不崩；清单稳定排序；同输入两次一致。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class RemoveTest {

    /** 构造书签快照；缺省第一章、灰色。 */
    private fun bm(id: String, bookId: String = "b1", chapter: Int = 0, color: Int = 0xFF888888.toInt()): RemoveBookmark =
        RemoveBookmark(id = id, bookId = bookId, chapterIndex = chapter, color = color)

    /** 从 Done 结论取汇总；取不到即断类型，断言直接失败。 */
    private fun summaryOf(result: RemoveResult) = (result as RemoveResult.Done).summary

    @Test
    fun `空选择返回 EmptySelection 不崩`() {
        // 红点：空集合被当成正常删除出零值汇总，本用例分支断言会红。
        val result = BookmarkRemove.remove(emptyList(), emptyList(), 1765000000000L)
        assertTrue(result is RemoveResult.EmptySelection)
    }

    @Test
    fun `单条删除计数并带出条目字段`() {
        // 红点：条目章节 / 颜色丢失，或删除计数丢一，本用例字段断言会红。
        val result = BookmarkRemove.remove(
            listOf(bm("k1", chapter = 3, color = 0xFF112233.toInt())),
            listOf("k1"),
            1765000000000L,
        )
        val summary = summaryOf(result)
        assertEquals(1, summary.deletedCount)
        assertEquals(1, summary.bookCount)
        assertEquals(1, summary.groups.size)
        val entry = summary.groups.first().entries.first()
        assertEquals("k1", entry.id)
        assertEquals(3, entry.chapterIndex)
        assertEquals(0xFF112233.toInt(), entry.color)
    }

    @Test
    fun `跨书混选按书归组且 bookCount 去重`() {
        // 红点：两条书签被并进同一组，或 bookCount 随条目数翻倍，本用例分组断言会红。
        val result = BookmarkRemove.remove(
            listOf(bm("k1", bookId = "书甲"), bm("k2", bookId = "书乙")),
            listOf("k1", "k2"),
            1765000000000L,
        )
        val summary = summaryOf(result)
        assertEquals(2, summary.deletedCount)
        assertEquals(2, summary.bookCount)
        // 组间按 bookId 字典序（compareTo 码点）：乙(4E59) < 甲(7532)，故书乙在前、书甲在后。
        assertEquals(listOf("书乙", "书甲"), summary.groups.map { it.bookId })
    }

    @Test
    fun `未知 id 剔除留痕且全部跳过落 AllSkipped`() {
        // 红点：查无 id 被算进删除数，或全跳过被当成正常空汇总，本用例分支与原因断言会红。
        val result = BookmarkRemove.remove(
            listOf(bm("k1")),
            listOf("ghost"),
            1765000000000L,
        )
        assertTrue(result is RemoveResult.AllSkipped)
        val allSkipped = result as RemoveResult.AllSkipped
        assertEquals(1, allSkipped.skipped.size)
        assertEquals(RemoveSkipReason.NOT_FOUND, allSkipped.skipped.first().reason)
        assertTrue(allSkipped.reason.isNotBlank())
    }

    @Test
    fun `空白选择 id 记 BLANK_ID`() {
        // 红点：空串 id 被定位成有效项，本用例原因断言会红。
        val result = BookmarkRemove.remove(
            listOf(bm("k1")),
            listOf(""),
            1765000000000L,
        )
        val allSkipped = result as RemoveResult.AllSkipped
        assertEquals(RemoveSkipReason.BLANK_ID, allSkipped.skipped.first().reason)
    }

    @Test
    fun `重复选中只认首次删除计数不翻倍`() {
        // 红点：重复条目被二次删除计数，或跳过清单漏记重复原因，本用例计数断言会红。
        val result = BookmarkRemove.remove(
            listOf(bm("k1"), bm("k2")),
            listOf("k1", "k1", "k2"),
            1765000000000L,
        )
        val summary = summaryOf(result)
        assertEquals(2, summary.deletedCount)
        assertEquals(1, summary.skipped.size)
        assertEquals(RemoveSkipReason.DUPLICATE_SELECTION, summary.skipped.first().reason)
    }

    @Test
    fun `组内条目按章节序号升序组间按 bookId 升序`() {
        // 红点：分组 / 条目随输入序裸排，本用例顺序断言会红。
        val result = BookmarkRemove.remove(
            listOf(
                bm("k2", bookId = "书乙", chapter = 1),
                bm("k1", bookId = "书甲", chapter = 2),
                bm("k3", bookId = "书甲", chapter = 0),
            ),
            listOf("k1", "k2", "k3"),
            1765000000000L,
        )
        val summary = summaryOf(result)
        // 组间字典序书乙在前、书甲在后；组内按章节升序：书乙组章 1，书甲组章 0、2。
        assertEquals(listOf("书乙", "书甲"), summary.groups.map { it.bookId })
        assertEquals(listOf(1), summary.groups.first().entries.map { it.chapterIndex })
        assertEquals(listOf(0, 2), summary.groups.last().entries.map { it.chapterIndex })
    }

    @Test
    fun `有效项与越界项混选时计数与留痕分开`() {
        // 红点：越界项混进删除清单，或有效项被跳过清单稀释，本用例计数断言会红。
        val result = BookmarkRemove.remove(
            listOf(bm("k1"), bm("k2")),
            listOf("k1", "ghost", "k2"),
            1765000000000L,
        )
        val summary = summaryOf(result)
        assertEquals(2, summary.deletedCount)
        assertEquals(1, summary.skipped.size)
        assertEquals(RemoveSkipReason.NOT_FOUND, summary.skipped.first().reason)
    }

    @Test
    fun `同输入两次汇总逐字段一致`() {
        // 红点：归组依赖随机序 / 时钟等不稳定源，两次汇总不等，本用例相等断言会红。
        val bookmarks = listOf(bm("k1", bookId = "书甲"), bm("k2", bookId = "书乙", chapter = 4))
        val first = BookmarkRemove.remove(bookmarks, listOf("k1", "k2"), 1765000000000L)
        val second = BookmarkRemove.remove(bookmarks, listOf("k1", "k2"), 1765000000000L)
        assertEquals(summaryOf(first), summaryOf(second))
    }

    @Test
    fun `单书多条删除全部归入同一组`() {
        // 红点：同书多条被拆散成多组，本用例组数断言会红。
        val result = BookmarkRemove.remove(
            listOf(bm("k1"), bm("k2"), bm("k3")),
            listOf("k1", "k2", "k3"),
            1765000000000L,
        )
        val summary = summaryOf(result)
        assertEquals(3, summary.deletedCount)
        assertEquals(1, summary.groups.size)
        assertEquals(3, summary.groups.first().entries.size)
    }

    @Test
    fun `跳过清单按原因权重稳定排序`() {
        // 红点：跳过清单按输入序裸排，本用例原因顺序断言会红。
        val result = BookmarkRemove.remove(
            listOf(bm("k1")),
            listOf("ghost", "", "ghost"),
            1765000000000L,
        )
        val allSkipped = result as RemoveResult.AllSkipped
        assertEquals(
            listOf(RemoveSkipReason.BLANK_ID, RemoveSkipReason.DUPLICATE_SELECTION, RemoveSkipReason.NOT_FOUND),
            allSkipped.skipped.map { it.reason },
        )
    }
}
