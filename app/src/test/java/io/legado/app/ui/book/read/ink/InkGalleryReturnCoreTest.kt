package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkGalleryReturnCore] 纯 JVM 单测（C1 记原位 / C2 回跳决策）：
 * 同页 / 跨页 / 跨章 / 空图集 / 越界夹取 / 负序号夹取 / 空章页兜底 / 页数为零章首降级。
 */
class InkGalleryReturnCoreTest {

    @Test
    fun `同页返回给 SamePage 决策 目标不变`() {
        val origin = InkGalleryReturnCore.recordOpen(0, 1, 20, galleryNonEmpty = true)
        val decision = InkGalleryReturnCore.decide(
            origin,
            currentChapterIndex = 0,
            currentPageIndex = 1,
            chapterCount = 5,
            pageCount = 3,
        )
        assertEquals(GalleryReturnKind.SamePage, decision?.kind)
        assertEquals(0, decision?.chapterIndex)
        assertEquals(1, decision?.pageIndex)
        assertEquals(20, decision?.chapterPos)
        assertFalse(decision?.degraded ?: true)
    }

    @Test
    fun `跨页返回给 CrossPage 决策 回原位页与原位位`() {
        val origin = InkGalleryReturnCore.recordOpen(0, 1, 20, galleryNonEmpty = true)
        val decision = InkGalleryReturnCore.decide(
            origin,
            currentChapterIndex = 0,
            currentPageIndex = 2,
            chapterCount = 5,
            pageCount = 3,
        )
        assertEquals(GalleryReturnKind.CrossPage, decision?.kind)
        assertEquals(0, decision?.chapterIndex)
        assertEquals(1, decision?.pageIndex)
        assertEquals(20, decision?.chapterPos)
        assertFalse(decision?.degraded ?: true)
    }

    @Test
    fun `跨章返回给 CrossChapter 决策 回原位章原位页`() {
        val origin = InkGalleryReturnCore.recordOpen(1, 2, 30, galleryNonEmpty = true)
        val decision = InkGalleryReturnCore.decide(
            origin,
            currentChapterIndex = 0,
            currentPageIndex = 0,
            chapterCount = 5,
            pageCount = 3,
        )
        assertEquals(GalleryReturnKind.CrossChapter, decision?.kind)
        assertEquals(1, decision?.chapterIndex)
        assertEquals(2, decision?.pageIndex)
        assertEquals(30, decision?.chapterPos)
        assertFalse(decision?.degraded ?: true)
    }

    @Test
    fun `空图集不记原位 决策为 null`() {
        val origin = InkGalleryReturnCore.recordOpen(0, 0, 0, galleryNonEmpty = false)
        assertNull(origin)
        assertNull(
            InkGalleryReturnCore.decide(origin, 0, 0, chapterCount = 5, pageCount = 3),
        )
        assertNull(
            InkGalleryReturnCore.decide(null, 0, 0, chapterCount = 5, pageCount = 3),
        )
    }

    @Test
    fun `章页越界夹取到首末`() {
        val origin = InkGalleryReturnCore.recordOpen(99, 99, 40, galleryNonEmpty = true)
        val decision = InkGalleryReturnCore.decide(
            origin,
            currentChapterIndex = 0,
            currentPageIndex = 0,
            chapterCount = 5,
            pageCount = 3,
        )
        assertEquals(4, decision?.chapterIndex)
        assertEquals(2, decision?.pageIndex)
        assertEquals(40, decision?.chapterPos)
    }

    @Test
    fun `负序号夹取到首章首页`() {
        val origin = InkGalleryReturnCore.recordOpen(-2, -1, 5, galleryNonEmpty = true)
        val decision = InkGalleryReturnCore.decide(
            origin,
            currentChapterIndex = 3,
            currentPageIndex = 2,
            chapterCount = 5,
            pageCount = 3,
        )
        assertEquals(GalleryReturnKind.CrossChapter, decision?.kind)
        assertEquals(0, decision?.chapterIndex)
        assertEquals(0, decision?.pageIndex)
        assertEquals(5, decision?.chapterPos)
    }

    @Test
    fun `章数为零不给决策 页数为零夹到首页`() {
        val origin = InkGalleryReturnCore.recordOpen(0, 1, 10, galleryNonEmpty = true)
        assertNull(
            InkGalleryReturnCore.decide(origin, 0, 0, chapterCount = 0, pageCount = 3),
        )
        val decision = InkGalleryReturnCore.decide(
            origin,
            currentChapterIndex = 0,
            currentPageIndex = 2,
            chapterCount = 5,
            pageCount = 0,
        )
        assertEquals(0, decision?.pageIndex)
        assertEquals(GalleryReturnKind.CrossPage, decision?.kind)
    }

    @Test
    fun `页数为零按章首降级 degraded 置真 原位位仍带出`() {
        val origin = InkGalleryReturnCore.recordOpen(2, 4, 36, galleryNonEmpty = true)
        val decision = InkGalleryReturnCore.decide(
            origin,
            currentChapterIndex = 0,
            currentPageIndex = 0,
            chapterCount = 5,
            pageCount = 0,
        )
        assertEquals(GalleryReturnKind.CrossChapter, decision?.kind)
        assertEquals(2, decision?.chapterIndex)
        // 拿不到页表：目标页夹到第 0 页（章首停），降级标记置真。
        assertEquals(0, decision?.pageIndex)
        assertTrue(decision?.degraded ?: false)
        // 原位字符位仍带出，供两段式第二段在章就绪后定位。
        assertEquals(36, decision?.chapterPos)
    }
}
