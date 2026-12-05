package io.legado.app.core.a2.progress2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * progress2 三件（Locator / Percent / ProgressStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：三值缺一标 partial 落章首；负数判 invalid；
 * 章索引越界钳末章标 clamped；进度按字数累计，总字数 <=0 判 invalid，
 * 进度钳 0..100 标 clamped；统计计数与平均偏移逐项对账。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Progress2Test {

    /** 正常：三值全齐且在范围内，解析结果原样保留，三标记全 false。 */
    @Test
    fun fullTripleResolvesUnchanged() {
        val r = Locator(2, 40, 5).resolve(totalChapters = 10)
        assertEquals(2, r.chapterIndex)
        assertEquals(40, r.chapterOffset)
        assertEquals(5, r.segmentOffset)
        assertFalse(r.partial)
        assertFalse(r.clamped)
        assertFalse(r.invalid)
    }

    /** 非法输入：章索引负数判 invalid，回退章首 0，不抛异常。 */
    @Test
    fun negativeChapterIsInvalidFallsBackToHead() {
        val r = Locator(-1, 40, 5).resolve(totalChapters = 10)
        assertTrue(r.invalid)
        assertEquals(0, r.chapterIndex)
        // 实现口径：仅非法章索引归零，其余偏移原样保留。
        assertEquals(40, r.chapterOffset)
    }

    /** 边界：章索引越界（>= 总章数）钳到末章并标 clamped。 */
    @Test
    fun chapterOutOfRangeClampsToLast() {
        val r = Locator(12, 4, 1).resolve(totalChapters = 10)
        assertTrue(r.clamped)
        assertFalse(r.invalid)
        assertEquals(9, r.chapterIndex)
    }

    /** 边界：目录未就绪（总章数 <=0）时跳过越界检查，索引原样保留。 */
    @Test
    fun missingCatalogSkipsRangeCheck() {
        val r = Locator(3, 2, 1).resolve(totalChapters = 0)
        assertFalse(r.clamped)
        assertEquals(3, r.chapterIndex)
    }

    /** 正常：缺章内偏移与段内偏移标 partial，偏移兜底为 0。 */
    @Test
    fun missingOffsetsArePartialAndFallBackToZero() {
        val r = Locator(2, null, null).resolve(totalChapters = 10)
        assertTrue(r.partial)
        assertEquals(2, r.chapterIndex)
        assertEquals(0, r.chapterOffset)
        assertEquals(0, r.segmentOffset)
    }

    /** 正常：缺章索引也算 partial，章索引兜底 0。 */
    @Test
    fun missingChapterIsPartial() {
        val r = Locator(null, 10, 3).resolve(totalChapters = 10)
        assertTrue(r.partial)
        assertEquals(0, r.chapterIndex)
    }

    /** 非法输入：偏移负数判 invalid，兜底 0；章索引不受牵连。 */
    @Test
    fun negativeOffsetIsInvalid() {
        val r = Locator(2, -1, -4).resolve(totalChapters = 10)
        assertTrue(r.invalid)
        assertEquals(0, r.chapterOffset)
        assertEquals(0, r.segmentOffset)
        assertEquals(2, r.chapterIndex)
    }

    /** 正常：字数累计进度，半数字数出 50%，无钳制标记。 */
    @Test
    fun percentByCharacterCount() {
        val p = Percent.of(500L, 1000L)
        assertFalse(p.invalid)
        assertFalse(p.clamped)
        assertEquals(50.0, p.value, 1e-9)
    }

    /** 非法输入：总字数 <=0 判 invalid，进度返 0，不除零。 */
    @Test
    fun nonPositiveTotalIsInvalid() {
        val p = Percent.of(100L, 0L)
        assertTrue(p.invalid)
        assertEquals(0.0, p.value, 1e-9)
        val p2 = Percent.of(100L, -5L)
        assertTrue(p2.invalid)
    }

    /** 边界：已读超出总字数，进度钳到 100 并标 clamped。 */
    @Test
    fun overCompletedClampsToHundred() {
        val p = Percent.of(1200L, 1000L)
        assertTrue(p.clamped)
        assertEquals(100.0, p.value, 1e-9)
    }

    /** 边界：已读为负按 0 钳并标 clamped。 */
    @Test
    fun negativeCompletedClampsToZero() {
        val p = Percent.of(-9L, 1000L)
        assertTrue(p.clamped)
        assertEquals(0.0, p.value, 1e-9)
    }

    /** 对账：统计器逐项累加 partial/clamped/invalid 计数。 */
    @Test
    fun statsRecordFlagsSeparately() {
        val recorder = ProgressStatsRecorder()
        recorder.record(Locator(2, 40, 5).resolve(10))
        recorder.record(Locator(null, 10, 3).resolve(10))
        recorder.record(Locator(12, 4, 1).resolve(10))
        recorder.record(Locator(-1, 4, 1).resolve(10))
        val s = recorder.snapshot()
        assertEquals(4L, s.locateCount)
        assertEquals(1L, s.partialCount)
        assertEquals(1L, s.clampedCount)
        assertEquals(1L, s.invalidCount)
    }

    /** 对账：平均章内偏移按上报次数摊；空记录返 0 不除零。 */
    @Test
    fun averageChapterOffsetAndEmptyBaseline() {
        val recorder = ProgressStatsRecorder()
        assertEquals(0.0, recorder.snapshot().avgChapterOffset, 1e-9)
        recorder.record(Locator(0, 30, 1).resolve(5))
        recorder.record(Locator(0, 50, 2).resolve(5))
        assertEquals(40.0, recorder.snapshot().avgChapterOffset, 1e-9)
        assertEquals(0.0, ProgressStats.Empty.avgChapterOffset, 1e-9)
    }
}
