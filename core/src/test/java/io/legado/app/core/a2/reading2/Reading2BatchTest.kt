package io.legado.app.core.a2.reading2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读进度纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：进度点定位、百分比双向换算、跨章偏移、边界夹取、
 * 回退保护拦截；游标步进与归一化。非法类用例断言「不抛异常且落到 Invalid 或
 * Clamped」。每条标注改坏哪条规则会让它红。
 */
class Reading2BatchTest {

    private fun point(chapter: Int, page: Int, ratio: Double = 0.0) =
        PageProgressMath.Point(chapterIndex = chapter, pageIndex = page, ratioInChapter = ratio)

    @Test
    fun `①合法进度点定位为 Assumed`() {
        // 红点：合法点被判越界，断言会红。
        val outcome = PageProgressMath.locate(point(1, 3), listOf(10, 20, 30))
        assertTrue(outcome is PageProgressMath.ProgressOutcome.Assumed)
        assertEquals(1, (outcome as PageProgressMath.ProgressOutcome.Assumed).point.chapterIndex)
    }

    @Test
    fun `②章序越界夹到首章并标 Clamped`() {
        // 红点：章序越界未夹取，或漏标原因，断言会红。
        val outcome = PageProgressMath.locate(point(-4, 0), listOf(10, 20))
        assertTrue(outcome is PageProgressMath.ProgressOutcome.Clamped)
        assertEquals(0, (outcome as PageProgressMath.ProgressOutcome.Clamped).point.chapterIndex)
    }

    @Test
    fun `③页序越界夹到章末并标 Clamped`() {
        // 红点：页序超界未压回 size-1，断言会红。
        val outcome = PageProgressMath.locate(point(0, 99), listOf(10, 20))
        assertTrue(outcome is PageProgressMath.ProgressOutcome.Clamped)
        assertEquals(9, (outcome as PageProgressMath.ProgressOutcome.Clamped).point.pageIndex)
    }

    @Test
    fun `④章内比例非法返回 Invalid`() {
        // 红点：坏比例走进定位比较穿出异常，断言会红。
        val outcome = PageProgressMath.locate(point(0, 1, 1.5), listOf(10))
        assertTrue(outcome is PageProgressMath.ProgressOutcome.Invalid)
        assertEquals("ratioInChapter", (outcome as PageProgressMath.ProgressOutcome.Invalid).field)
    }

    @Test
    fun `⑤章节表为空返回 Invalid 兜底点`() {
        // 红点：空表走进章节下标访问，断言会红。
        val outcome = PageProgressMath.locate(point(0, 0), emptyList())
        assertTrue(outcome is PageProgressMath.ProgressOutcome.Invalid)
        assertEquals(0, (outcome as PageProgressMath.ProgressOutcome.Invalid).fallback.pageIndex)
    }

    @Test
    fun `⑥合法点换算全书百分比`() {
        // 红点：百分比未按章前页数 + 章内进度折算，断言会红。
        val percent = PageProgressMath.toPercent(point(1, 2), listOf(10, 20, 30))
        assertEquals((12.0 / 60.0) * 100.0, percent, 1e-9)
    }

    @Test
    fun `⑦百分比反推进度点落在对应章`() {
        // 红点：反推章节定位错章，断言会红。
        // 20% × 60 页 = 12 页：第 0 章 10 页已满，落第 1 章第 2 页（与用例⑥ point(1,2)↔20% 往返一致）。
        val outcome = PageProgressMath.fromPercent(percent = 20.0, chapterSizes = listOf(10, 20, 30))
        assertTrue(outcome is PageProgressMath.ProgressOutcome.Assumed)
        assertEquals(1, (outcome as PageProgressMath.ProgressOutcome.Assumed).point.chapterIndex)
    }

    @Test
    fun `⑧百分比越界返回 Invalid`() {
        // 红点：>100 或 NaN 百分比反推出假进度，断言会红。
        val high = PageProgressMath.fromPercent(120.0, listOf(10, 20))
        assertTrue(high is PageProgressMath.ProgressOutcome.Invalid)
        val nan = PageProgressMath.fromPercent(Double.NaN, listOf(10, 20))
        assertTrue(nan is PageProgressMath.ProgressOutcome.Invalid)
    }

    @Test
    fun `⑨百分比贴近末尾夹到章末`() {
        // 红点：满幅百分比未落到末章末页，断言会红。
        val outcome = PageProgressMath.fromPercent(100.0, listOf(10, 20))
        assertTrue(outcome is PageProgressMath.ProgressOutcome.Clamped)
        assertEquals(19, (outcome as PageProgressMath.ProgressOutcome.Clamped).point.pageIndex)
    }

    @Test
    fun `⑩跨章偏移带入剩余页到下一章`() {
        // 红点：剩余页未按较小值带入，断言会红。
        val outcome = PageProgressMath.crossChapterOffset(
            currentPage = 7,
            currentChapterSize = 10,
            nextChapterSize = 8,
        )
        assertTrue(outcome is PageProgressMath.ProgressOutcome.Assumed)
        assertEquals(3, (outcome as PageProgressMath.ProgressOutcome.Assumed).point.pageIndex)
    }

    @Test
    fun `⑪跨章偏移章页数非法返回 Invalid`() {
        // 红点：非正章页数参与减法，断言会红。
        val outcome = PageProgressMath.crossChapterOffset(currentPage = 1, currentChapterSize = 0, nextChapterSize = 8)
        assertTrue(outcome is PageProgressMath.ProgressOutcome.Invalid)
    }

    @Test
    fun `⑫回退超容差被拦截并保留已读进度`() {
        // 红点：回退未拦截，候选被写回，断言会红。
        val previous = point(2, 10, 0.5)
        val candidate = point(0, 1, 0.0)
        val outcome = PageProgressMath.guardRollback(previous, candidate)
        assertTrue(outcome is PageProgressMath.ProgressOutcome.Clamped)
        assertEquals(previous, (outcome as PageProgressMath.ProgressOutcome.Clamped).point)
    }

    @Test
    fun `⑬进度未落后时放行候选`() {
        // 红点：小幅回退被误拦截，断言会红。
        val previous = point(1, 5, 0.0)
        val candidate = point(1, 6, 0.0)
        val outcome = PageProgressMath.guardRollback(previous, candidate)
        assertTrue(outcome is PageProgressMath.ProgressOutcome.Assumed)
        assertEquals(candidate, (outcome as PageProgressMath.ProgressOutcome.Assumed).point)
    }

    @Test
    fun `⑭回退容差非法返回 Invalid 不启用保护`() {
        // 红点：负容差仍参与比较，断言会红。
        val outcome = PageProgressMath.guardRollback(point(0, 0), point(0, 0), tolerance = -1.0)
        assertTrue(outcome is PageProgressMath.ProgressOutcome.Invalid)
    }

    @Test
    fun `⑮游标步进夹边且记录器分桶归集`() {
        // 红点：步进越界未夹回，或记录器三态混桶，断言会红。
        val cursor = ChapterCursor.Cursor(chapterIndex = 0, pageIndex = 1)
        val forward = ChapterCursor.move(cursor, delta = 5, chapterSize = 10)
        assertTrue(forward is ChapterCursor.CursorOutcome.Assumed)
        val backward = ChapterCursor.move(cursor, delta = -9, chapterSize = 10)
        assertTrue(backward is ChapterCursor.CursorOutcome.Clamped)
        assertEquals(0, (backward as ChapterCursor.CursorOutcome.Clamped).cursor.pageIndex)

        val recorder = ReadingProgressStats.Recorder()
        recorder.recordProgress(PageProgressMath.locate(point(1, 3), listOf(10, 20)))
        recorder.recordCursor(forward)
        recorder.recordCursor(backward)
        recorder.recordRollbackBlocked()
        val snapshot = recorder.snapshot()
        assertEquals(3, snapshot.navCount)
        assertEquals(2, snapshot.assumedCount)
        assertEquals(1, snapshot.clampedCount)
        assertEquals(1, snapshot.rollbackGuardedCount)
        assertFalse(snapshot.invalidCount > 0)
        assertTrue(recorder.hasValidEntry())
    }
}
