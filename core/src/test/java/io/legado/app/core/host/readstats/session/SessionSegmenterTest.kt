package io.legado.app.core.host.readstats.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读会话分段器纯 JVM 单测：主路径（连续阅读成一段）/ 边界（空事件流、章节切换、停顿断开）/
 * 段序与净时长口径齐，断言均为具体值。
 */
class SessionSegmenterTest {

    /** 主路径：同章、相邻间隔均不超阈值 → 一段连续阅读，净时长 2000ms，前进 120 字。 */
    @Test
    fun `continuous events form one continuous segment`() {
        val events = listOf(
            ReadEvent(atMs = 0, chapterIndex = 0, positionChars = 0),
            ReadEvent(atMs = 1000, chapterIndex = 0, positionChars = 50),
            ReadEvent(atMs = 2000, chapterIndex = 0, positionChars = 120),
        )
        val segments = SessionSegmenter.segment(events, pauseThresholdMs = 3000L)
        assertEquals(1, segments.size)
        val seg = segments[0]
        assertEquals(0, seg.order)
        assertEquals(2000L, seg.netMs)
        assertEquals(120, seg.charsRead)
        assertEquals(0, seg.chapterIndex)
        assertTrue(seg.kind is SegmentKind.Continuous)
    }

    /** 边界：空事件流返空列表，不返 null。 */
    @Test
    fun `empty event stream returns empty segment list`() {
        val segments = SessionSegmenter.segment(emptyList(), pauseThresholdMs = 3000L)
        assertTrue(segments.isEmpty())
    }

    /** 章节切换：相邻事件章号不同 → 两段，前段记章 0，新段记章 1。 */
    @Test
    fun `chapter change splits into two segments`() {
        val events = listOf(
            ReadEvent(atMs = 0, chapterIndex = 0, positionChars = 0),
            ReadEvent(atMs = 1000, chapterIndex = 1, positionChars = 0),
        )
        val segments = SessionSegmenter.segment(events, pauseThresholdMs = 3000L)
        assertEquals(2, segments.size)
        assertEquals(0, segments[0].chapterIndex)
        assertEquals(1, segments[1].chapterIndex)
        assertEquals(0, segments[0].order)
        assertEquals(1, segments[1].order)
    }

    /** 停顿断开：间隔 5000ms 超过阈值 3000ms → 两段。 */
    @Test
    fun `gap above pause threshold splits into two segments`() {
        val events = listOf(
            ReadEvent(atMs = 0, chapterIndex = 0, positionChars = 0),
            ReadEvent(atMs = 5000, chapterIndex = 0, positionChars = 80),
        )
        val segments = SessionSegmenter.segment(events, pauseThresholdMs = 3000L)
        assertEquals(2, segments.size)
        assertEquals(0, segments[0].chapterIndex)
        assertEquals(0, segments[1].chapterIndex)
    }
}
