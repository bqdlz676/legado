package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 阅读层四件边界单测（空态 / 横排空态 / 离线策略 / 无障碍读法）。
 *
 * 这一组文件的历史教训：它们是 12-12 的 X48（`89eaff478` 引入、`736596633` 回滚）连带删掉的，
 * 因为回滚只撤了界面侧调用，没人再引用它们。现在由本测 + 阅读面接线共同持有引用，
 * 任何「零引用清理」都不会再判它们死。
 *
 * 断言口径：只钉「边界归类正确 + 文案不为空 + 不该出手时绝不出手」，
 * 不钉具体措辞的逐字文本——措辞被产品改字不该让测试红。
 */
class InkReaderFallbackTest {

    // ────────────────────────── InkEmptyStates ──────────────────────────

    @Test
    fun empty_hint_ready_state_yields_null() {
        // 就绪态必须返回 null：否则空态层会在每次翻页闪一下。
        assertNull(InkEmptyStates.hintFor(InkTextPageState.Ready(pageIndex = 0, pageCount = 3)))
    }

    @Test
    fun empty_hint_covers_four_boundaries_with_text() {
        val states = listOf(
            InkTextPageState.NoBook,
            InkTextPageState.NoChapter,
            InkTextPageState.EmptyContent,
            InkTextPageState.LayoutFailed,
        )
        states.forEach { state ->
            val hint = InkEmptyStates.hintFor(state)
            assertNotNull("$state 必须有空态文案", hint)
            hint!!
            assertTrue("标题不能为空", hint.title.isNotBlank())
            assertTrue("说明不能为空", hint.detail.isNotBlank())
            assertEquals(state, hint.kind)
        }
    }

    @Test
    fun layout_failed_is_retryable_but_no_book_is_not() {
        assertTrue(
            InkEmptyStates.hintFor(InkTextPageState.LayoutFailed)!!.retryable
        )
        assertFalse(
            InkEmptyStates.hintFor(InkTextPageState.NoBook)!!.retryable
        )
    }

    @Test
    fun fallback_never_returns_null() {
        val hint = InkEmptyStates.fallback(InkTextPageState.EmptyContent)
        assertTrue(hint.title.isNotBlank())
        assertTrue(hint.detail.isNotBlank())
        assertTrue(hint.retryable)
    }

    // ────────────────────────── InkOfflinePolicy ──────────────────────────

    @Test
    fun no_failure_means_no_banner_even_when_offline() {
        // 离线但本章已在手不算故障：不能把正常阅读报成离线。
        val outcome = InkOfflinePolicy.decide(online = false, cachedPageCount = 5, failed = false)
        assertTrue(outcome is InkOfflinePolicy.OfflineOutcome.None)
        assertNull(InkOfflinePolicy.bannerOf(outcome))
        assertNull(InkOfflinePolicy.hintOf(outcome))
        assertFalse(InkOfflinePolicy.retryVisible(outcome))
    }

    @Test
    fun online_failure_offers_retry_banner() {
        val outcome = InkOfflinePolicy.decide(online = true, cachedPageCount = 0, failed = true)
        assertTrue(outcome is InkOfflinePolicy.OfflineOutcome.Retry)
        assertNotNull(InkOfflinePolicy.bannerOf(outcome))
        assertNull("有正文候选时不该铺整页空态", InkOfflinePolicy.hintOf(outcome))
        assertTrue(InkOfflinePolicy.retryVisible(outcome))
    }

    @Test
    fun offline_with_cache_reads_cache_without_hint() {
        val outcome = InkOfflinePolicy.decide(online = false, cachedPageCount = 7, failed = true)
        assertTrue(outcome is InkOfflinePolicy.OfflineOutcome.ReadingCache)
        assertEquals(7, (outcome as InkOfflinePolicy.OfflineOutcome.ReadingCache).cachedPageCount)
        assertNotNull(InkOfflinePolicy.bannerOf(outcome))
        assertNull(InkOfflinePolicy.hintOf(outcome))
        assertFalse("读缓存时不给重试，避免盖掉已在手的正文", InkOfflinePolicy.retryVisible(outcome))
    }

    @Test
    fun offline_without_cache_gives_full_empty_hint_and_retry() {
        val outcome = InkOfflinePolicy.decide(online = false, cachedPageCount = 0, failed = true)
        assertTrue(outcome is InkOfflinePolicy.OfflineOutcome.NoCache)
        val hint = InkOfflinePolicy.hintOf(outcome)
        assertNotNull(hint)
        assertTrue(hint!!.retryable)
        assertTrue("整页空态已经说明白了，不必再叠横幅", InkOfflinePolicy.bannerOf(outcome) == null)
        assertTrue(InkOfflinePolicy.retryVisible(outcome))
    }

    @Test
    fun offline_no_cache_borrows_no_chapter_as_placeholder_kind() {
        // 锁定「借用」这件事是显式决定、不是误写：sealed 状态集暂无离线无缓存成员，
        // NoCache 借用 NoChapter 占位；将来若补独立态 / 解耦分类，本断言必须随之一并改。
        val outcome = InkOfflinePolicy.decide(online = false, cachedPageCount = 0, failed = true)
        val hint = InkOfflinePolicy.hintOf(outcome)
        assertNotNull(hint)
        assertEquals(InkTextPageState.NoChapter, hint!!.kind)
        // 重试口径以 retryable 为准，不能被借用态 NoChapter 带偏成「不可重试」。
        assertTrue(hint.retryable)
    }

    @Test
    fun negative_cache_count_is_clamped() {
        val outcome = InkOfflinePolicy.decide(online = false, cachedPageCount = -3, failed = true)
        assertTrue(outcome is InkOfflinePolicy.OfflineOutcome.NoCache)
    }

    // ────────────────────── InkOfflineFallback（三输入派生） ──────────────────────

    @Test
    fun offline_fallback_null_chapter_has_zero_cached_pages() {
        // 章未就绪按 0 缓存计，不许把 null 当成有缓存。
        assertEquals(0, InkOfflineFallback.cachedPageCount(null))
    }

    @Test
    fun offline_fallback_loading_status_is_not_a_failure() {
        // 加载中 / 自动换源等状态文案混在 msg 通道里，不得误判成载章失败（否则正常阅读被报离线）。
        assertFalse(InkOfflineFallback.chapterFailed(msg = "加载中…", failCount = 0))
        assertFalse(InkOfflineFallback.chapterFailed(msg = "正在自动换源", failCount = 0))
        assertFalse(InkOfflineFallback.chapterFailed(msg = null, failCount = 0))
    }

    @Test
    fun offline_fallback_recognizes_concrete_error_signals() {
        // 失败计数 > 0、失败占位文案、目录失败前缀三条既有信号都算失败。
        assertTrue(InkOfflineFallback.chapterFailed(msg = null, failCount = 1))
        assertTrue(InkOfflineFallback.chapterFailed(msg = "加载正文失败\n没有书源", failCount = 0))
        assertTrue(InkOfflineFallback.chapterFailed(msg = "LoadTocError:boom", failCount = 0))
    }

    @Test
    fun offline_fallback_online_error_yields_retry() {
        // 在线 + 失败信号：出 Retry 横幅，不给整页空态。
        val outcome = InkOfflineFallback.evaluate(
            online = true,
            chapter = null,
            failCount = 0,
            msg = "加载正文失败\n超时",
        )
        assertTrue(outcome is InkOfflinePolicy.OfflineOutcome.Retry)
        assertNotNull(InkOfflinePolicy.bannerOf(outcome))
        assertNull(InkOfflinePolicy.hintOf(outcome))
        assertTrue(InkOfflinePolicy.retryVisible(outcome))
    }

    @Test
    fun offline_fallback_offline_no_cache_yields_nocache() {
        // 离线 + 无章无缓存 + 失败信号：整页空态 + 重试。
        val outcome = InkOfflineFallback.evaluate(
            online = false,
            chapter = null,
            failCount = 0,
            msg = "加载正文失败\n没有书源",
        )
        assertTrue(outcome is InkOfflinePolicy.OfflineOutcome.NoCache)
        assertNotNull(InkOfflinePolicy.hintOf(outcome))
        assertTrue(InkOfflinePolicy.retryVisible(outcome))
    }

    @Test
    fun offline_fallback_no_failure_signal_is_none_offline() {
        // 离线但没有任何失败信号（本章已在手）：不出横幅、不给重试。
        val outcome = InkOfflineFallback.evaluate(
            online = false,
            chapter = null,
            failCount = 0,
            msg = null,
        )
        assertTrue(outcome is InkOfflinePolicy.OfflineOutcome.None)
    }

    // ────────────────────────── HorizontalEmptyStates ──────────────────────────

    @Test
    fun horizontal_slots_all_have_text() {
        HorizontalEmptyStates.Slot.values().forEach { slot ->
            val hint = HorizontalEmptyStates.hintFor(slot)
            assertEquals(slot, hint.slot)
            assertTrue(hint.title.isNotBlank())
            assertTrue(hint.detail.isNotBlank())
        }
    }

    @Test
    fun toc_empty_counts_usable_titles_not_size() {
        assertTrue(HorizontalEmptyStates.isTocEmpty(emptyList()))
        // 列表非空但章节名全是空白/占位：用户看到三行空白，按空处理。
        assertTrue(HorizontalEmptyStates.isTocEmpty(listOf("", "   ", null)))
        assertFalse(HorizontalEmptyStates.isTocEmpty(listOf("", "第一章 风起", null)))
    }

    @Test
    fun digest_empty_ignores_blank_shell_entries() {
        assertTrue(HorizontalEmptyStates.isDigestEmpty(emptyList()))
        assertTrue(HorizontalEmptyStates.isDigestEmpty(listOf("", " \n ")))
        assertFalse(HorizontalEmptyStates.isDigestEmpty(listOf("", "少无适俗韵")))
    }

    // ────────────────────────── InkA11y ──────────────────────────

    @Test
    fun page_description_uses_one_based_index_and_clamps() {
        assertEquals("第 1 页，共 5 页", InkA11y.pageDescription(null, pageIndex = 0, pageCount = 5))
        // 越界索引夹到末页，不能读成「第 99 页」。
        assertEquals("第 5 页，共 5 页", InkA11y.pageDescription(null, pageIndex = 99, pageCount = 5))
        assertEquals("第 1 页，共 5 页", InkA11y.pageDescription(null, pageIndex = -7, pageCount = 5))
    }

    @Test
    fun page_description_prepends_chapter_title_when_present() {
        val text = InkA11y.pageDescription("  逍遥游  ", pageIndex = 2, pageCount = 9)
        assertTrue(text.contains("逍遥游"))
        assertTrue(text.contains("第 3 页，共 9 页"))
    }

    @Test
    fun empty_chapter_has_its_own_reading() {
        assertEquals("这一章还没有内容", InkA11y.pageDescription(null, pageIndex = 0, pageCount = 0))
        assertEquals("《秋水》还没有内容", InkA11y.pageDescription("秋水", 0, 0))
        assertEquals("这一章还没有内容", InkA11y.announcePage(0, 0))
    }

    @Test
    fun announce_and_progress_are_guarded() {
        assertEquals("第 2 页，共 4 页", InkA11y.announcePage(1, 4))
        assertEquals("已读 0%", InkA11y.progressDescription(Float.NaN))
        assertEquals("已读 100%", InkA11y.progressDescription(1.7f))
        assertEquals("已读 42%", InkA11y.progressDescription(0.42f))
    }
}
