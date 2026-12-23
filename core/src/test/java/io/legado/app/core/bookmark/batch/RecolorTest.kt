package io.legado.app.core.bookmark.batch

import io.legado.app.core.bookmark.batch.recolor.BookmarkRecolor
import io.legado.app.core.bookmark.batch.recolor.RecolorBookmark
import io.legado.app.core.bookmark.batch.recolor.RecolorResult
import io.legado.app.core.bookmark.batch.recolor.RecolorSkipReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BookmarkRecolor] 批量改色纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：未知 id 留痕不改色；同色跳过不写；重复只认首次；
 * 空白 id 留痕；明细 / 跳过清单稳定排序；空选择不崩；同输入两次一致。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class RecolorTest {

    /** 构造书签快照；缺省第一章、灰色。 */
    private fun bm(id: String, bookId: String = "b1", chapter: Int = 0, color: Int = 0xFF888888.toInt()): RecolorBookmark =
        RecolorBookmark(id = id, bookId = bookId, chapterIndex = chapter, color = color)

    /** 从 Done 结论取汇总；取不到即断类型，断言直接失败。 */
    private fun summaryOf(result: RecolorResult) = (result as RecolorResult.Done).summary

    @Test
    fun `空选择返回 EmptySelection 不出回执`() {
        // 红点：空集合被当成正常改色出零值汇总，本用例分支断言会红。
        val result = BookmarkRecolor.recolor(emptyList(), emptyList(), 0xFF112233.toInt(), 1765000000000L)
        assertTrue(result is RecolorResult.EmptySelection)
    }

    @Test
    fun `单条有效改色计数与明细正确`() {
        // 红点：from/to 色记错、或 bookId 章节丢失，本用例明细断言会红。
        val result = BookmarkRecolor.recolor(
            listOf(bm("k1", chapter = 2, color = 0xFFAAAAAA.toInt())),
            listOf("k1"),
            0xFF112233.toInt(),
            1765000000000L,
        )
        val summary = summaryOf(result)
        assertEquals(1, summary.changedCount)
        assertEquals(0, summary.unchangedCount)
        assertEquals(1, summary.changes.size)
        assertEquals(0xFFAAAAAA.toInt(), summary.changes.first().fromColor)
        assertEquals(0xFF112233.toInt(), summary.changes.first().toColor)
        assertEquals("b1", summary.changes.first().bookId)
        assertEquals(2, summary.changes.first().chapterIndex)
    }

    @Test
    fun `未知 id 计入 NOT_FOUND 留痕不改色`() {
        // 红点：查无 id 被算进改色数，或跳过原因记错，本用例计数与原因断言会红。
        val result = BookmarkRecolor.recolor(
            listOf(bm("k1")),
            listOf("ghost"),
            0xFF112233.toInt(),
            1765000000000L,
        )
        val summary = summaryOf(result)
        assertEquals(0, summary.changedCount)
        assertEquals(1, summary.skipped.size)
        assertEquals(RecolorSkipReason.NOT_FOUND, summary.skipped.first().reason)
    }

    @Test
    fun `同色书签跳过不写进 unchanged 计数`() {
        // 红点：同色项被当成有效写值，或 unchanged 漏计，本用例计数与原因断言会红。
        val result = BookmarkRecolor.recolor(
            listOf(bm("k1", color = 0xFF555555.toInt())),
            listOf("k1"),
            0xFF555555.toInt(),
            1765000000000L,
        )
        val summary = summaryOf(result)
        assertEquals(0, summary.changedCount)
        assertEquals(1, summary.unchangedCount)
        assertTrue(summary.changes.isEmpty())
        assertEquals(RecolorSkipReason.ALREADY_SAME_COLOR, summary.skipped.first().reason)
    }

    @Test
    fun `重复选中只认首次其余记 DUPLICATE`() {
        // 红点：重复条目被二次计数，或跳过清单漏记重复原因，本用例计数断言会红。
        val result = BookmarkRecolor.recolor(
            listOf(bm("k1"), bm("k2")),
            listOf("k1", "k1", "k2"),
            0xFF112233.toInt(),
            1765000000000L,
        )
        val summary = summaryOf(result)
        assertEquals(2, summary.changedCount)
        assertEquals(1, summary.skipped.size)
        assertEquals(RecolorSkipReason.DUPLICATE_SELECTION, summary.skipped.first().reason)
    }

    @Test
    fun `空白选择 id 记 BLANK_ID`() {
        // 红点：空串 id 被定位成有效项，本用例原因与计数断言会红。
        val result = BookmarkRecolor.recolor(
            listOf(bm("k1")),
            listOf(""),
            0xFF112233.toInt(),
            1765000000000L,
        )
        val summary = summaryOf(result)
        assertEquals(0, summary.changedCount)
        assertEquals(RecolorSkipReason.BLANK_ID, summary.skipped.first().reason)
    }

    @Test
    fun `跨书混选明细各自带出所属 bookId`() {
        // 红点：明细 bookId 串书或丢失，本用例归组断言会红。
        val result = BookmarkRecolor.recolor(
            listOf(bm("k1", bookId = "书甲"), bm("k2", bookId = "书乙")),
            listOf("k1", "k2"),
            0xFF112233.toInt(),
            1765000000000L,
        )
        val summary = summaryOf(result)
        assertEquals(listOf("书甲", "书乙"), summary.changes.map { it.bookId })
    }

    @Test
    fun `两条有效改色都计数且明细按 id 升序`() {
        // 红点：明细随输入序裸排，或第二条丢计，本用例顺序与计数断言会红。
        val result = BookmarkRecolor.recolor(
            listOf(bm("k2"), bm("k1")),
            listOf("k2", "k1"),
            0xFF112233.toInt(),
            1765000000000L,
        )
        val summary = summaryOf(result)
        assertEquals(2, summary.changedCount)
        assertEquals(listOf("k1", "k2"), summary.changes.map { it.id })
    }

    @Test
    fun `跳过清单按原因权重与 id 稳定排序`() {
        // 红点：跳过清单按输入序裸排，本用例原因顺序断言会红。
        val result = BookmarkRecolor.recolor(
            listOf(bm("k1", color = 0xFF555555.toInt())),
            listOf("ghost", "", "k1", "ghost"),
            0xFF555555.toInt(),
            1765000000000L,
        )
        val summary = summaryOf(result)
        assertEquals(
            listOf(
                RecolorSkipReason.BLANK_ID,
                RecolorSkipReason.DUPLICATE_SELECTION,
                RecolorSkipReason.NOT_FOUND,
                RecolorSkipReason.ALREADY_SAME_COLOR,
            ),
            summary.skipped.map { it.reason },
        )
    }

    @Test
    fun `同输入两次汇总逐字段一致`() {
        // 红点：归类依赖随机序 / 时钟等不稳定源，两次汇总不等，本用例相等断言会红。
        val bookmarks = listOf(bm("k1"), bm("k2", bookId = "书乙", chapter = 4))
        val first = BookmarkRecolor.recolor(bookmarks, listOf("k1", "k2"), 0xFF112233.toInt(), 1765000000000L)
        val second = BookmarkRecolor.recolor(bookmarks, listOf("k1", "k2"), 0xFF112233.toInt(), 1765000000000L)
        assertEquals(summaryOf(first), summaryOf(second))
    }

    @Test
    fun `目标色统一写入每条明细 toColor`() {
        // 红点：部分明细 toColor 漏写或保留原色，本用例颜色断言会红。
        val result = BookmarkRecolor.recolor(
            listOf(bm("k1"), bm("k2")),
            listOf("k1", "k2"),
            0xFF777777.toInt(),
            1765000000000L,
        )
        val summary = summaryOf(result)
        assertTrue(summary.changes.all { it.toColor == 0xFF777777.toInt() })
    }
}
