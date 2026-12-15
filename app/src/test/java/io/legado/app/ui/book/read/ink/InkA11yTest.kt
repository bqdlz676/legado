package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 阅读层无障碍读法矩阵单测（纯 JVM，不碰 Compose / View）。
 *
 * 锁三类口径：
 *  - 章名有 / 无：有章名前缀「《章名》」，无章名（null / 纯空白）退化为纯页序，绝不念「《null》」；
 *  - 边界夹取：0 页不念「共 0 页」，越界页序夹到首末页；进度 0f / 1f / NaN / 越界全部收口；
 *  - 播报口径：[InkA11y.announcePage] 只报页序、不带章名，与 [InkA11y.pageDescription] 区分。
 *
 * 断言口径：文案装配规则稳定（1 起页序、夹取区间、百分比兜底），逐字钉死；
 * 产品若改语气措辞，应先改 InkA11y 再同步本测。
 */
class InkA11yTest {

    // ────────────────────────── 章名有 / 无 ──────────────────────────

    @Test
    fun page_description_with_title_prepends_book_chapter() {
        // 章名非空：前缀《章名》，页序 1 起。
        assertEquals(
            "《逍遥游》第 3 页，共 9 页",
            InkA11y.pageDescription("逍遥游", pageIndex = 2, pageCount = 9),
        )
    }

    @Test
    fun page_description_without_title_falls_back_to_page_only() {
        // null 章名：不念「《null》」，只剩纯页序。
        assertEquals(
            "第 3 页，共 9 页",
            InkA11y.pageDescription(null, pageIndex = 2, pageCount = 9),
        )
    }

    @Test
    fun page_description_blank_title_is_treated_as_missing() {
        // 纯空白章名按缺失处理：trim 后为空即不带《》前缀。
        assertEquals(
            "第 3 页，共 9 页",
            InkA11y.pageDescription("   ", pageIndex = 2, pageCount = 9),
        )
    }

    // ────────────────────────── 0 页 / 空章 ──────────────────────────

    @Test
    fun page_description_zero_pages_announces_empty_chapter() {
        // 总页数 0（空章 / 排版失败）不许念「共 0 页」。
        assertEquals("这一章还没有内容", InkA11y.pageDescription(null, pageIndex = 0, pageCount = 0))
        assertEquals("《秋水》还没有内容", InkA11y.pageDescription("秋水", pageIndex = 0, pageCount = 0))
    }

    // ────────────────────────── 越界页序夹取 ──────────────────────────

    @Test
    fun page_description_clamps_out_of_range_index() {
        // 下标越界夹到末页 / 首页，不能读成「第 99 页」或「第 -7 页」。
        assertEquals("第 5 页，共 5 页", InkA11y.pageDescription(null, pageIndex = 99, pageCount = 5))
        assertEquals("第 1 页，共 5 页", InkA11y.pageDescription(null, pageIndex = -7, pageCount = 5))
    }

    // ────────────────────────── 进度描述兜底 ──────────────────────────

    @Test
    fun progress_description_boundary_values() {
        assertEquals("已读 0%", InkA11y.progressDescription(0f))
        assertEquals("已读 100%", InkA11y.progressDescription(1f))
    }

    @Test
    fun progress_description_nan_falls_back_to_zero() {
        // NaN 不是合法进度：归 0%，不能念「已读 NaN%」。
        assertEquals("已读 0%", InkA11y.progressDescription(Float.NaN))
    }

    @Test
    fun progress_description_out_of_range_is_clamped() {
        assertEquals("已读 100%", InkA11y.progressDescription(1.7f))
        assertEquals("已读 0%", InkA11y.progressDescription(-0.3f))
        assertEquals("已读 42%", InkA11y.progressDescription(0.42f))
    }

    // ────────────────────────── 播报口径差异 ──────────────────────────

    @Test
    fun announce_page_carries_no_chapter_title() {
        // 翻页短播报只报页序：同输入下不带章名，也不出现《》括号。
        val announce = InkA11y.announcePage(pageIndex = 2, pageCount = 9)
        assertEquals("第 3 页，共 9 页", announce)
        assertFalse(announce.contains("逍遥游"))
        assertFalse(announce.contains("《"))
        assertFalse(announce.contains("》"))
    }

    @Test
    fun announce_and_description_differ_only_by_title() {
        // 同一就绪页：页签描述带章名，翻页播报不带；页序 / 页数口径两者一致。
        val description = InkA11y.pageDescription("逍遥游", pageIndex = 2, pageCount = 9)
        val announce = InkA11y.announcePage(pageIndex = 2, pageCount = 9)
        assertTrue(description.contains("《逍遥游》"))
        assertTrue(description.contains("第 3 页，共 9 页"))
        assertEquals("第 3 页，共 9 页", announce)
    }

    @Test
    fun announce_page_zero_pages_announces_empty_chapter() {
        assertEquals("这一章还没有内容", InkA11y.announcePage(pageIndex = 0, pageCount = 0))
    }
}
