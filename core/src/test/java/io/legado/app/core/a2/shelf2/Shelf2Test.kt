package io.legado.app.core.a2.shelf2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * shelf2 三件（Order / Group / ShelfStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：四模式排序；手动序号冲突标 collision 按书名次键
 * 稳定排序；组名空白判 invalid 归未分组；同书多组标 dupGroup 只留首个；
 * 统计分模式计数、两项脏数据计数与平均组内书数逐项对账。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Shelf2Test {

    private fun entry(
        id: String,
        title: String,
        author: String,
        lastRead: Long = 0L,
        manual: Int? = null,
    ) = BookEntry(id, title, author, lastRead, manual)

    /** 正常：最近阅读模式按时刻倒序，新读的排前面。 */
    @Test
    fun recentReadSortsDescending() {
        val books = listOf(
            entry("b", "乙", "作者乙", lastRead = 200L),
            entry("a", "甲", "作者甲", lastRead = 500L),
            entry("c", "丙", "作者丙", lastRead = 100L),
        )
        val result = BookOrder.sort(books, SortMode.RECENT_READ)
        assertEquals(listOf("a", "b", "c"), result.ordered.map { it.id })
        assertEquals(0L, result.collisionCount)
    }

    /** 正常：书名模式按标题升序。 */
    @Test
    fun titleSortsAscending() {
        val books = listOf(
            entry("b", "周易", "作者"),
            entry("a", "楚辞", "作者"),
            entry("c", "诗经", "作者"),
        )
        val result = BookOrder.sort(books, SortMode.TITLE)
        // core 无 locale / 拼音序，书名按 Unicode 码点升序：周(5468) < 楚(695A) < 诗(8BD7)。
        assertEquals(listOf("b", "a", "c"), result.ordered.map { it.id })
    }

    /** 正常：作者模式按作者升序，同作者再按书名。 */
    @Test
    fun authorSortsThenTitle() {
        val books = listOf(
            entry("b", "下篇", "杜甫"),
            entry("a", "上篇", "杜甫"),
            entry("c", "诗集", "李白"),
        )
        val result = BookOrder.sort(books, SortMode.AUTHOR)
        assertEquals(listOf("c", "a", "b"), result.ordered.map { it.id })
    }

    /** 正常：手动模式按显式序号升序。 */
    @Test
    fun manualSortsByExplicitOrder() {
        val books = listOf(
            entry("b", "乙", "作者", manual = 3),
            entry("a", "甲", "作者", manual = 1),
            entry("c", "丙", "作者", manual = 2),
        )
        val result = BookOrder.sort(books, SortMode.MANUAL)
        assertEquals(listOf("a", "c", "b"), result.ordered.map { it.id })
    }

    /** 边界：手动序号冲突标 collision，冲突条目按书名次键稳定排序。 */
    @Test
    fun manualCollisionBrokenByTitle() {
        val books = listOf(
            entry("b", "乙书", "作者", manual = 1),
            entry("a", "甲书", "作者", manual = 1),
            entry("c", "丙书", "作者", manual = 2),
        )
        val result = BookOrder.sort(books, SortMode.MANUAL)
        assertEquals(2L, result.collisionCount)
        assertEquals(listOf("b", "a", "c"), result.ordered.map { it.id })
    }

    /** 边界：未给手动序号的条目下沉末尾，不参与撞号计数。 */
    @Test
    fun missingManualOrderGoesLast() {
        val books = listOf(
            entry("b", "乙", "作者", manual = null),
            entry("a", "甲", "作者", manual = 1),
        )
        val result = BookOrder.sort(books, SortMode.MANUAL)
        assertEquals(listOf("a", "b"), result.ordered.map { it.id })
        assertEquals(0L, result.collisionCount)
    }

    /** 非法输入：组名纯空白判 invalid，归入未分组清单。 */
    @Test
    fun blankGroupNameIsInvalidUngrouped() {
        val result = BookGrouping.assign(
            listOf(GroupAssignment("b1", "   "), GroupAssignment("b2", null)),
        )
        assertEquals(0, result.groups.size)
        assertEquals(listOf("b1", "b2"), result.ungrouped)
        assertEquals(2L, result.invalidCount)
        assertEquals(0L, result.dupGroupCount)
    }

    /** 正常：有效组名进入对应组，组内去重。 */
    @Test
    fun validAssignmentEntersGroup() {
        val result = BookGrouping.assign(
            listOf(
                GroupAssignment("b1", "史书"),
                GroupAssignment("b2", "诗集"),
                GroupAssignment("b1", "史书"),
            ),
        )
        assertEquals(listOf("b1"), result.groups["史书"])
        assertEquals(listOf("b2"), result.groups["诗集"])
        assertEquals(1L, result.dupGroupCount)
    }

    /** 边界：同书落到第二个不同组标 dupGroup，只保留首个组。 */
    @Test
    fun duplicateGroupKeepsFirstOnly() {
        val result = BookGrouping.assign(
            listOf(
                GroupAssignment("b1", "史书"),
                GroupAssignment("b1", "诗集"),
            ),
        )
        assertEquals(listOf("b1"), result.groups["史书"])
        assertFalse(result.groups.containsKey("诗集"))
        assertEquals(1L, result.dupGroupCount)
    }

    /** 正常：组表按首次出现顺序保留，便于上层稳定渲染。 */
    @Test
    fun groupsKeepInsertionOrder() {
        val result = BookGrouping.assign(
            listOf(
                GroupAssignment("b1", "乙组"),
                GroupAssignment("b2", "甲组"),
                GroupAssignment("b3", "乙组"),
            ),
        )
        assertEquals(listOf("乙组", "甲组"), result.groups.keys.toList())
    }

    /** 对账：统计器分模式累计排序次数，并带回冲突计数。 */
    @Test
    fun statsCountPerModeAndCollision() {
        val recorder = ShelfStatsRecorder()
        recorder.recordSort(SortMode.RECENT_READ)
        recorder.recordSort(SortMode.TITLE)
        recorder.recordSort(SortMode.AUTHOR)
        recorder.recordSort(SortMode.MANUAL)
        recorder.recordCollision(2L)
        val s = recorder.snapshot()
        assertEquals(1L, s.recentCount)
        assertEquals(1L, s.titleCount)
        assertEquals(1L, s.authorCount)
        assertEquals(1L, s.manualCount)
        assertEquals(4L, s.sortTotal)
        assertEquals(2L, s.collisionCount)
    }

    /** 对账：平均组内书数按组数摊；无组返 0 不除零。 */
    @Test
    fun averageBooksPerGroupAndEmptyBaseline() {
        val recorder = ShelfStatsRecorder()
        assertEquals(0.0, recorder.snapshot().avgBooksPerGroup, 1e-9)
        recorder.recordGroup(
            BookGrouping.assign(
                listOf(
                    GroupAssignment("b1", "甲组"),
                    GroupAssignment("b2", "甲组"),
                    GroupAssignment("b3", "乙组"),
                ),
            ),
        )
        val s = recorder.snapshot()
        assertEquals(1.5, s.avgBooksPerGroup, 1e-9)
        assertEquals(0L, s.dupGroupCount)
        assertEquals(0L, s.invalidCount)
    }

    /** 边界：空清单排序返空、冲突 0；空分组返空表、未分组空。 */
    @Test
    fun emptyInputsReturnEmpty() {
        val order = BookOrder.sort(emptyList(), SortMode.MANUAL)
        assertTrue(order.ordered.isEmpty())
        assertEquals(0L, order.collisionCount)
        val group = BookGrouping.assign(emptyList())
        assertTrue(group.groups.isEmpty())
        assertTrue(group.ungrouped.isEmpty())
        assertEquals(0.0, ShelfStats.Empty.avgBooksPerGroup, 1e-9)
    }
}
