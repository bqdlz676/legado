package io.legado.app.core.reading.session

import io.legado.app.core.reading.model.ChapterRef
import io.legado.app.core.reading.model.ReadingPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 会话层纯 JVM 单测（只用 org.junit，禁 kotlin.test）。
 *
 * 覆盖：跨章 next/prev、页内推进与章尾自动跨章、全文首尾停住不越界、seek 夹取、
 * [ChapterIndex.globalPercent] 单调、[SessionTimeline] 空闲超窗口不计、[SessionHistory]
 * 回退一页。时间一律入参传入，测试内不读系统钟。
 */
class ReadingSessionTest {

    private fun chapters(): List<ChapterRef> = listOf(
        ChapterRef(0, "首章", 0, 10),
        ChapterRef(1, "中章", 10, 25),
        ChapterRef(2, "末章", 25, 40),
    )

    private fun newSession(chapterIndex: Int = 0, offset: Int = 0) =
        ReadingSession(ChapterIndex(chapters()), ReadingPosition(chapterIndex, offset, 0f))

    @Test
    fun `翻到下一章落在下一章首字`() {
        val next = newSession(0, 0).nextChapter()
        assertEquals(1, next.chapterIndex)
        assertEquals(0, next.charOffset)
    }

    @Test
    fun `末章再翻下一章原地停住`() {
        val next = newSession(2, 15).nextChapter()
        assertEquals(2, next.chapterIndex)
        assertEquals(15, next.charOffset)
    }

    @Test
    fun `翻到上一章落在上一章末字`() {
        val prev = newSession(1, 0).prevChapter()
        assertEquals(0, prev.chapterIndex)
        assertEquals(10, prev.charOffset)
    }

    @Test
    fun `首章再翻上一章原地停住`() {
        val prev = newSession(0, 10).prevChapter()
        assertEquals(0, prev.chapterIndex)
        assertEquals(10, prev.charOffset)
    }

    @Test
    fun `seek 落到指定章号偏移`() {
        val pos = newSession().seek(2, 7)
        assertEquals(2, pos.chapterIndex)
        assertEquals(7, pos.charOffset)
    }

    @Test
    fun `seek 越界章号偏移夹到合法位置`() {
        val pos = newSession().seek(-5, 999)
        // 章号夹到 [0, lastIndex]：负章号贴到首章；偏移夹到首章长度 10（normalized 契约）。
        assertEquals(0, pos.chapterIndex)
        assertEquals(10, pos.charOffset)
    }

    @Test
    fun `页内向后推进先吃到章尾`() {
        val session = newSession(0, 3)
        session.onPageTurned(true)
        assertEquals(0, session.position().chapterIndex)
        assertEquals(10, session.position().charOffset)
    }

    @Test
    fun `章尾再向后推进自动进入下一章首字`() {
        val session = newSession(0, 10)
        session.onPageTurned(true)
        assertEquals(1, session.position().chapterIndex)
        assertEquals(0, session.position().charOffset)
    }

    @Test
    fun `章首向前推进自动退回上一章末字`() {
        val session = newSession(1, 0)
        session.onPageTurned(false)
        assertEquals(0, session.position().chapterIndex)
        assertEquals(10, session.position().charOffset)
    }

    @Test
    fun `章内向前推进先退到章首`() {
        val session = newSession(1, 8)
        session.onPageTurned(false)
        assertEquals(1, session.position().chapterIndex)
        assertEquals(0, session.position().charOffset)
    }

    @Test
    fun `全书末页向后翻不越界`() {
        val session = newSession(2, 15)
        session.onPageTurned(true)
        assertEquals(2, session.position().chapterIndex)
        assertEquals(15, session.position().charOffset)
    }

    @Test
    fun `全书首页向前翻不越界`() {
        val session = newSession(0, 0)
        session.onPageTurned(false)
        assertEquals(0, session.position().chapterIndex)
        assertEquals(0, session.position().charOffset)
    }

    @Test
    fun `全书进度百分比随位置单调递增`() {
        val index = ChapterIndex(chapters())
        assertTrue(index.globalPercent(0, 0) < index.globalPercent(0, 10))
        assertTrue(index.globalPercent(0, 10) < index.globalPercent(1, 15))
        assertEquals(1f, index.globalPercent(2, 15), 1e-6f)
    }

    @Test
    fun `时间线连续上报累计有效时长`() {
        val timeline = SessionTimeline(15 * 60_000L)
        timeline.mark(0L, 0)
        timeline.mark(60_000L, 1)
        assertEquals(120_000L, timeline.readingMs(120_000L))
    }

    @Test
    fun `时间线空闲超窗口不计入时长`() {
        val timeline = SessionTimeline(15 * 60_000L)
        timeline.mark(0L, 0)
        timeline.mark(20 * 60_000L, 1) // 间隔 20 分钟，超出 15 分钟窗口
        assertEquals(0L, timeline.readingMs(40 * 60_000L))
    }

    @Test
    fun `时间线统计触达章节数`() {
        val timeline = SessionTimeline()
        timeline.mark(0L, 0)
        timeline.mark(10_000L, 2)
        timeline.mark(20_000L, 0)
        assertEquals(2, timeline.chaptersTouched())
    }

    @Test
    fun `历史记录最新位置并可回退一页`() {
        val history = SessionHistory()
        history.push(ReadingPosition(0, 0, 0f))
        history.push(ReadingPosition(1, 5, 0f))
        assertEquals(1, history.last()!!.chapterIndex)
        assertEquals(0, history.back()!!.chapterIndex)
    }

    @Test
    fun `历史只有一条时回退不掏空`() {
        val history = SessionHistory()
        history.push(ReadingPosition(0, 0, 0f))
        assertEquals(0, history.back()!!.chapterIndex)
    }
}
