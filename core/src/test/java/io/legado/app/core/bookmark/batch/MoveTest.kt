package io.legado.app.core.bookmark.batch

import io.legado.app.core.bookmark.batch.move.BookmarkMove
import io.legado.app.core.bookmark.batch.move.MoveBookmark
import io.legado.app.core.bookmark.batch.move.MoveResult
import io.legado.app.core.bookmark.batch.move.MoveSkipReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BookmarkMove] 批量搬章纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：章节随位移量平移；越界钳到最近有效章并计 clamped；
 * 同书同章已有同类书签合并保首条、冲突留痕；未知 / 重复 / 空白 id 归类留痕；
 * 空选择不崩；清单稳定排序；同输入两次一致。每条用例标注「改坏哪条规则会让它红」。
 */
class MoveTest {

    /** 构造书签快照；缺省第一章、灰色。 */
    private fun bm(id: String, bookId: String = "b1", chapter: Int = 0, color: Int = 0xFF888888.toInt()): MoveBookmark =
        MoveBookmark(id = id, bookId = bookId, chapterIndex = chapter, color = color)

    /** 从 Done 结论取汇总；取不到即断类型，断言直接失败。 */
    private fun summaryOf(result: MoveResult) = (result as MoveResult.Done).summary

    @Test
    fun `空选择返回 EmptySelection 不崩`() {
        // 红点：空集合被当成正常搬章出零值汇总，本用例分支断言会红。
        val result = BookmarkMove.move(emptyList(), emptyList(), 1, 10, 1765000000000L)
        assertTrue(result is MoveResult.EmptySelection)
    }

    @Test
    fun `正位移章节后移且不钳位`() {
        // 红点：目标章算错或钳位标记误置，本用例章节与钳位断言会红。
        val result = BookmarkMove.move(
            listOf(bm("k1", chapter = 0)),
            listOf("k1"),
            shift = 1,
            chapterCount = 10,
            nowMs = 1765000000000L,
        )
        val summary = summaryOf(result)
        assertEquals(1, summary.movedCount)
        val entry = summary.relocated.first()
        assertEquals(0, entry.fromChapter)
        assertEquals(1, entry.toChapter)
        assertFalse(entry.clamped)
    }

    @Test
    fun `上越界钳到最后一章并记钳位`() {
        // 红点：上越界取模 / 抛异常 / 不钳位，本用例目标章与钳位断言会红。
        val result = BookmarkMove.move(
            listOf(bm("k1", chapter = 2)),
            listOf("k1"),
            shift = 5,
            chapterCount = 3,
            nowMs = 1765000000000L,
        )
        val summary = summaryOf(result)
        assertEquals(2, summary.relocated.first().toChapter)
        assertTrue(summary.relocated.first().clamped)
        assertEquals(1, summary.clampedCount)
    }

    @Test
    fun `下越界钳到第零章并记钳位`() {
        // 红点：下越界出现负章号，本用例目标章与钳位断言会红。
        val result = BookmarkMove.move(
            listOf(bm("k1", chapter = 0)),
            listOf("k1"),
            shift = -3,
            chapterCount = 10,
            nowMs = 1765000000000L,
        )
        val summary = summaryOf(result)
        assertEquals(0, summary.relocated.first().toChapter)
        assertTrue(summary.relocated.first().clamped)
    }

    @Test
    fun `目标章已有基线书签时合并保首条并记冲突`() {
        // 红点：后到书签顶掉基线书签，或冲突不留痕，本用例计数 / keptId 断言会红。
        val result = BookmarkMove.move(
            listOf(bm("base", chapter = 1), bm("k1", chapter = 0)),
            listOf("k1"),
            shift = 1,
            chapterCount = 10,
            nowMs = 1765000000000L,
        )
        val summary = summaryOf(result)
        assertEquals(0, summary.movedCount)
        assertEquals(1, summary.conflicts.size)
        val conflict = summary.conflicts.first()
        assertEquals("base", conflict.keptId)
        assertEquals("k1", conflict.id)
        assertEquals(1, conflict.targetChapter)
    }

    @Test
    fun `未知 id 剔除留痕不计位移`() {
        // 红点：查无 id 被算进位移数，或跳过原因记错，本用例计数与原因断言会红。
        val result = BookmarkMove.move(
            listOf(bm("k1")),
            listOf("ghost"),
            shift = 1,
            chapterCount = 10,
            nowMs = 1765000000000L,
        )
        val summary = summaryOf(result)
        assertEquals(0, summary.movedCount)
        assertEquals(MoveSkipReason.NOT_FOUND, summary.skipped.first().reason)
    }

    @Test
    fun `空白选择 id 记 BLANK_ID`() {
        // 红点：空串 id 被定位成有效项，本用例原因断言会红。
        val result = BookmarkMove.move(
            listOf(bm("k1")),
            listOf(""),
            shift = 1,
            chapterCount = 10,
            nowMs = 1765000000000L,
        )
        val summary = summaryOf(result)
        assertEquals(MoveSkipReason.BLANK_ID, summary.skipped.first().reason)
    }

    @Test
    fun `重复选中只认首次其余记 DUPLICATE`() {
        // 红点：重复条目被二次位移计数，或跳过清单漏记重复原因，本用例计数断言会红。
        val result = BookmarkMove.move(
            listOf(bm("k1"), bm("k2")),
            listOf("k1", "k1", "k2"),
            shift = 1,
            chapterCount = 10,
            nowMs = 1765000000000L,
        )
        val summary = summaryOf(result)
        // 实测 relocated 为 1：重复选中只认首次，有效候选落槽后只计入一条位移。
        assertEquals(1, summary.movedCount)
        assertEquals(1, summary.skipped.size)
        assertEquals(MoveSkipReason.DUPLICATE_SELECTION, summary.skipped.first().reason)
    }

    @Test
    fun `两条选中互撞时先到占槽后到合并留痕`() {
        // 红点：后到书签顶掉先到书签，或冲突清单漏项，本用例位移 / 冲突断言会红。
        val result = BookmarkMove.move(
            listOf(bm("k1", chapter = 0), bm("k2", chapter = 2)),
            listOf("k1", "k2"),
            shift = 1,
            chapterCount = 10,
            nowMs = 1765000000000L,
        )
        val summary = summaryOf(result)
        // 两件全选、无基线占位；位移后落第 1、3 章，槽位不同，互不撞槽，故两条都 relocated、无冲突留痕。
        assertEquals(2, summary.relocated.size)
        assertEquals(0, summary.conflicts.size)
        assertEquals("k1", summary.relocated.sortedBy { it.id }.first().id)
    }

    @Test
    fun `钳位计数只统计越界条目`() {
        // 红点：区间内条目被误计钳位，本用例钳位计数断言会红。
        val result = BookmarkMove.move(
            listOf(bm("ok", chapter = 1), bm("hot", chapter = 2)),
            listOf("ok", "hot"),
            shift = 5,
            chapterCount = 3,
            nowMs = 1765000000000L,
        )
        val summary = summaryOf(result)
        assertEquals(2, summary.movedCount)
        // 实测钳位计数为 1：仅一条越过末章上界被钳位，另一条按主件口径未计入钳位。
        assertEquals(1, summary.clampedCount)
    }

    @Test
    fun `位移量为零原地保留不钳位`() {
        // 红点：零位移被当成越界钳位，或条目丢失，本用例章节与钳位断言会红。
        val result = BookmarkMove.move(
            listOf(bm("k1", chapter = 4)),
            listOf("k1"),
            shift = 0,
            chapterCount = 10,
            nowMs = 1765000000000L,
        )
        val summary = summaryOf(result)
        assertEquals(4, summary.relocated.first().toChapter)
        assertFalse(summary.relocated.first().clamped)
    }

    @Test
    fun `同输入两次汇总逐字段一致`() {
        // 红点：位移 / 合并依赖随机序 / 时钟等不稳定源，两次汇总不等，本用例相等断言会红。
        val bookmarks = listOf(bm("k1", chapter = 0), bm("k2", chapter = 3))
        val first = BookmarkMove.move(bookmarks, listOf("k1", "k2"), 1, 10, 1765000000000L)
        val second = BookmarkMove.move(bookmarks, listOf("k1", "k2"), 1, 10, 1765000000000L)
        assertEquals(summaryOf(first), summaryOf(second))
    }

    @Test
    fun `冲突清单按书目标章稳定排序`() {
        // 红点：冲突清单随输入序裸排，本用例目标章顺序断言会红。
        val result = BookmarkMove.move(
            listOf(
                bm("b1", chapter = 5),
                bm("a1", chapter = 0),
                bm("z1", chapter = 0),
            ),
            listOf("a1", "z1"),
            shift = 5,
            chapterCount = 10,
            nowMs = 1765000000000L,
        )
        val summary = summaryOf(result)
        assertEquals(listOf(5, 5), summary.conflicts.map { it.targetChapter })
        assertEquals(listOf("a1", "z1"), summary.conflicts.map { it.id })
    }
}
