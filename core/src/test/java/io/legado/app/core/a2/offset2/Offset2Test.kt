package io.legado.app.core.a2.offset2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * offset2 三件（OffsetLocator / Model / OffsetStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：半开区间 [cumStart, cumEnd)；偏移 / 章节 / 百分比互算；
 * 越界夹回端点并标 CLAMPED；目录空或长度为负判 INVALID；统计三态分桶对账。
 */
class Offset2Test {

    private val lengths = listOf(10, 20, 30)

    /** 正例：首章内偏移 5，全书偏移 5，进度约 8.33%。 */
    @Test
    fun locateFirstChapter() {
        val result = OffsetLocator.locate(5, lengths)
        val point = requireNotNull(result.point)
        assertEquals(0, point.chapterIndex)
        assertEquals(5, point.offsetInChapter)
        assertEquals(5, point.globalOffset)
        assertEquals(8.33, point.percent, 1e-9)
        assertEquals(Mark2.PLAIN, result.mark)
    }

    /** 边界：偏移 10 是第二章章首，章内偏移 0。 */
    @Test
    fun locateChapterBoundary() {
        val result = OffsetLocator.locate(10, lengths)
        val point = requireNotNull(result.point)
        assertEquals(1, point.chapterIndex)
        assertEquals(0, point.offsetInChapter)
        assertEquals(10, point.globalOffset)
    }

    /** 正例：末章内偏移 25，全书偏移 55。 */
    @Test
    fun locateLastChapter() {
        val result = OffsetLocator.locate(55, lengths)
        val point = requireNotNull(result.point)
        assertEquals(2, point.chapterIndex)
        assertEquals(25, point.offsetInChapter)
        assertEquals(55, point.globalOffset)
    }

    /** 非法收口：负偏移夹回 0 并标 CLAMPED。 */
    @Test
    fun locateNegativeOffsetClamped() {
        val result = OffsetLocator.locate(-4, lengths)
        val point = requireNotNull(result.point)
        assertEquals(Mark2.CLAMPED, result.mark)
        assertEquals(0, point.globalOffset)
        assertEquals(0, point.offsetInChapter)
    }

    /** 边界：偏移等于总字数贴尾，夹到末章末位 59。 */
    @Test
    fun locateOffsetAtTotalClampedToLast() {
        val result = OffsetLocator.locate(60, lengths)
        val point = requireNotNull(result.point)
        assertEquals(Mark2.CLAMPED, result.mark)
        assertEquals(59, point.globalOffset)
        assertEquals(29, point.offsetInChapter)
    }

    /** 正例：章节号 + 章内偏移反查，第二章章内 3 对应全书偏移 13。 */
    @Test
    fun locateChapterReverseLookup() {
        val result = OffsetLocator.locateChapter(1, 3, lengths)
        val point = requireNotNull(result.point)
        assertEquals(1, point.chapterIndex)
        assertEquals(3, point.offsetInChapter)
        assertEquals(13, point.globalOffset)
    }

    /** 边界：章内偏移为负夹回 0 并标 CLAMPED。 */
    @Test
    fun locateChapterOffsetNegativeClamped() {
        val result = OffsetLocator.locateChapter(1, -2, lengths)
        val point = requireNotNull(result.point)
        assertEquals(Mark2.CLAMPED, result.mark)
        assertEquals(0, point.offsetInChapter)
    }

    /** 非法收口：章节号越界返 null 并标 INVALID。 */
    @Test
    fun locateChapterIndexOutOfRangeInvalid() {
        val result = OffsetLocator.locateChapter(9, 0, lengths)
        assertNull(result.point)
        assertEquals(Mark2.INVALID, result.mark)
    }

    /** 正例：50% 换算全书偏移 30。 */
    @Test
    fun percentToOffsetMiddle() {
        val result = OffsetLocator.percentToOffset(50.0, 60)
        assertEquals(30, result.offset)
        assertEquals(Mark2.PLAIN, result.mark)
    }

    /** 边界：0% 与 100% 分别落偏移 0 与 60。 */
    @Test
    fun percentToOffsetEndpoints() {
        assertEquals(0, OffsetLocator.percentToOffset(0.0, 60).offset)
        assertEquals(60, OffsetLocator.percentToOffset(100.0, 60).offset)
    }

    /** 非法收口：百分比越界夹回端点并标 CLAMPED。 */
    @Test
    fun percentToOutOfRangeClamped() {
        assertEquals(0, OffsetLocator.percentToOffset(-10.0, 60).offset)
        val high = OffsetLocator.percentToOffset(120.0, 60)
        assertEquals(60, high.offset)
        assertEquals(Mark2.CLAMPED, high.mark)
    }

    /** 正例：偏移 30 换算进度 50.0%。 */
    @Test
    fun offsetToPercentMiddle() {
        val result = OffsetLocator.offsetToPercent(30, 60)
        assertEquals(50.0, result.percent, 1e-9)
        assertEquals(Mark2.PLAIN, result.mark)
    }

    /** 边界：负偏移换算进度按 0.0 计。 */
    @Test
    fun offsetToPercentNegativeIsZero() {
        val result = OffsetLocator.offsetToPercent(-5, 60)
        assertEquals(0.0, result.percent, 1e-9)
    }

    /** 正例：第二章半开区间 [10,30)，长度 20。 */
    @Test
    fun chapterBoundsSecondChapter() {
        val bounds = OffsetLocator.chapterBounds(1, lengths)
        requireNotNull(bounds)
        assertEquals(10, bounds.startOffset)
        assertEquals(30, bounds.endOffset)
        assertEquals(20, bounds.length)
    }

    /** 非法收口：空目录定位返 null 并标 INVALID；统计快照三态对账。 */
    @Test
    fun emptyLayoutInvalidAndRecorderSnapshot() {
        val empty = OffsetLocator.locate(0, emptyList())
        assertNull(empty.point)
        assertEquals(Mark2.INVALID, empty.mark)

        val negativeLen = OffsetLocator.locate(0, listOf(-3, 5))
        assertEquals(Mark2.INVALID, negativeLen.mark)

        val recorder = OffsetStats2Recorder()
        recorder.recordLocate(empty)
        recorder.recordChapter(OffsetLocator.locateChapter(0, 0, lengths))
        recorder.recordConvert(OffsetLocator.percentToOffset(120.0, 60))
        val snap = recorder.snapshot()
        assertEquals(1, snap.invalidCount)
        assertEquals(1, snap.clampedCount)
        assertTrue(snap.rounds >= 3)
        assertEquals(OffsetStats2.Empty.convertCount, 0)
    }
}
