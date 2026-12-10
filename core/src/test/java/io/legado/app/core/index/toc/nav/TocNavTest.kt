package io.legado.app.core.index.toc.nav

import io.legado.app.core.index.toc.nav.TocCursor.NavChapter
import io.legado.app.core.index.toc.nav.TocLocate.LocateResult.Fallback
import io.legado.app.core.index.toc.nav.TocLocate.LocateResult.Found
import io.legado.app.core.index.toc.nav.TocLocate.LocateResult.EmptyCatalog
import io.legado.app.core.index.toc.nav.TocSort.TocSortKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TocCursor] / [TocLocate] / [TocSort] / [TocMark] 导航层单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：前后跳不越界不回绕、跨卷跳相邻卷首条、章序命中 / 越序回落最近、
 * 标题全等 / 包含 / 全失回落、三档稳定排序与章序兜底、已读书签独立叠加且折叠不清标记。
 */
class TocNavTest {

    /** 夹具：两卷两章，层级交替，供游标与定位遍历。 */
    private fun items(): List<NavChapter> = listOf(
        NavChapter(0, "卷一", 0, 100, 1000),
        NavChapter(1, "第一章 山中", 1, 30, 2000),
        NavChapter(2, "卷二", 0, 120, 1500),
        NavChapter(3, "第二章 海上", 1, 40, 3000),
    )

    @Test
    fun `中间条目下一跳取下一条章序`() {
        assertEquals(2, TocCursor.next(items(), 1))
    }

    @Test
    fun `末条再往后返回 null 不回绕`() {
        assertNull(TocCursor.next(items(), 3))
    }

    @Test
    fun `中间条目上一跳取上一条章序`() {
        assertEquals(0, TocCursor.prev(items(), 1))
    }

    @Test
    fun `首条再往前返回 null 不越界`() {
        assertNull(TocCursor.prev(items(), 0))
    }

    @Test
    fun `跨卷下一跳落到下一顶层卷首条`() {
        assertEquals(2, TocCursor.nextVolume(items(), 1))
    }

    @Test
    fun `跨卷上一跳落到上一顶层卷首条`() {
        // 从下标 3（第二章，level1）向前找首个 level≤1 的条目：下标 2 卷二卷首（level0），故返 2（TocCursor:64-67）。
        assertEquals(2, TocCursor.prevVolume(items(), 3))
    }

    @Test
    fun `按章序命中返回对应条目`() {
        val result = TocLocate.byChapterNo(items(), 2)
        assertTrue(result is Found)
        assertEquals(2, (result as Found).chapterNo)
    }

    @Test
    fun `章序越表回落位次最近条目`() {
        val result = TocLocate.byChapterNo(items(), 99)
        assertTrue(result is Fallback)
        assertEquals(3, (result as Fallback).chapterNo)
    }

    @Test
    fun `标题全等命中`() {
        val result = TocLocate.byTitle(items(), "卷二")
        assertTrue(result is Found)
        assertEquals(2, (result as Found).chapterNo)
    }

    @Test
    fun `标题包含命中`() {
        val result = TocLocate.byTitle(items(), "山")
        assertTrue(result is Found)
        assertEquals(1, (result as Found).chapterNo)
    }

    @Test
    fun `标题全失回落最近条目并附原因`() {
        val result = TocLocate.byTitle(items(), "九霄云外")
        assertTrue(result is Fallback)
        assertTrue((result as Fallback).reason.isNotEmpty())
    }

    @Test
    fun `按章序升序排出天然顺序`() {
        val sorted = TocSort.sort(items(), TocSortKey.ChapterNo)
        assertEquals(listOf(0, 1, 2, 3), sorted.map { it.chapterNo })
    }

    @Test
    fun `按字数降序大字数在前`() {
        val sorted = TocSort.sort(items(), TocSortKey.CharCount, descending = true)
        assertEquals(listOf(2, 0, 3, 1), sorted.map { it.chapterNo })
    }

    @Test
    fun `同字数稳定排序 兜底章序升序`() {
        val tied = listOf(
            NavChapter(5, "乙", 1, 50, 100),
            NavChapter(2, "甲", 1, 50, 200),
        )
        val sorted = TocSort.sort(tied, TocSortKey.CharCount)
        assertEquals(listOf(2, 5), sorted.map { it.chapterNo })
    }

    @Test
    fun `按更新时间降序新时间在前`() {
        val sorted = TocSort.sort(items(), TocSortKey.UpdateTime, descending = true)
        assertEquals(listOf(3, 1, 2, 0), sorted.map { it.chapterNo })
    }

    @Test
    fun `已读与书签独立叠加 互不覆盖`() {
        val marks = TocMark.overlay(items(), readChapterNos = setOf(1), bookmarkChapterNos = setOf(3))
        assertTrue(marks[1].read)
        assertFalse(marks[1].bookmarked)
        assertTrue(marks[3].bookmarked)
        assertFalse(marks[3].read)
        assertFalse(marks[0].read)
    }

    @Test
    fun `折叠隐藏后仍可按章序回查原标记`() {
        val marks = TocMark.overlay(items(), readChapterNos = setOf(3), bookmarkChapterNos = emptySet())
        val hidden = TocMark.markFor(3, marks)
        assertTrue(hidden != null && hidden.read)
    }

    @Test
    fun `空表定位落空目录态`() {
        assertTrue(TocLocate.byChapterNo(emptyList(), 1) is EmptyCatalog)
        assertTrue(TocLocate.byTitle(emptyList(), "卷") is EmptyCatalog)
    }
}
