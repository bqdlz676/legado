package io.legado.app.core.a2.chapter2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * chapter2 三件（SplitContract / Validator / ChapterStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：章长低于下限并入前章留痕；缺章号标 unnumbered
 * 顺延；章号重复或倒退判 continuityBroken；区间重叠 / 越界标 overlap 钳回；
 * 空章单列标 emptyChapter；统计计数与平均章长逐项对账。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Chapter2Test {

    /** 正常：两章章长达标、章号递增、样式可辨，三标记全 false，连续性未断。 */
    @Test
    fun fullChaptersPassClean() {
        val outcome = SplitContract.split(
            listOf(
                RawChapter(1, "第一章 开端", 320, TitleStyle.CHAPTER),
                RawChapter(2, "第二章 展开", 410, TitleStyle.CHAPTER),
            ),
        )
        assertFalse(outcome.continuityBroken)
        assertEquals(2, outcome.chapters.size)
        outcome.chapters.forEach {
            assertFalse(it.tooShort)
            assertFalse(it.unnumbered)
            assertNull(it.mergedInto)
        }
    }

    /** 正常：短章并入前章，前章长度累加，短章留痕标 mergedInto。 */
    @Test
    fun tooShortMergesIntoPredecessor() {
        val outcome = SplitContract.split(
            listOf(
                RawChapter(1, "第一章", 300, TitleStyle.CHAPTER),
                RawChapter(2, "残篇", 50, TitleStyle.CHAPTER),
            ),
        )
        val predecessor = outcome.chapters[0]
        val short = outcome.chapters[1]
        assertEquals(350, predecessor.length)
        assertTrue(short.tooShort)
        assertEquals(0, short.mergedInto)
    }

    /** 边界：开篇第一章即太短，无前章可并，独立保留并标 tooShort。 */
    @Test
    fun leadingTooShortStandsAlone() {
        val outcome = SplitContract.split(
            listOf(RawChapter(null, "短序", 30, TitleStyle.PROLOGUE)),
        )
        val chapter = outcome.chapters[0]
        assertTrue(chapter.tooShort)
        assertNull(chapter.mergedInto)
    }

    /** 正常：缺章号标 unnumbered，ordinal 仍按出现次序顺延。 */
    @Test
    fun unnumberedFlagAndOrdinalPreserved() {
        val outcome = SplitContract.split(
            listOf(
                RawChapter(1, "第一章", 300, TitleStyle.CHAPTER),
                RawChapter(null, "无题", 300, TitleStyle.CHAPTER),
                RawChapter(3, "第三章", 300, TitleStyle.CHAPTER),
            ),
        )
        assertFalse(outcome.chapters[0].unnumbered)
        assertTrue(outcome.chapters[1].unnumbered)
        assertFalse(outcome.chapters[2].unnumbered)
        assertEquals(1, outcome.chapters[1].ordinal)
    }

    /** 非法输入：章号重复判连续性断裂。 */
    @Test
    fun duplicateNumberBreaksContinuity() {
        val outcome = SplitContract.split(
            listOf(
                RawChapter(1, "甲", 300, TitleStyle.CHAPTER),
                RawChapter(1, "乙", 300, TitleStyle.CHAPTER),
            ),
        )
        assertTrue(outcome.continuityBroken)
    }

    /** 非法输入：章号倒退判连续性断裂。 */
    @Test
    fun decreasingNumberBreaksContinuity() {
        val outcome = SplitContract.split(
            listOf(
                RawChapter(2, "甲", 300, TitleStyle.CHAPTER),
                RawChapter(1, "乙", 300, TitleStyle.CHAPTER),
            ),
        )
        assertTrue(outcome.continuityBroken)
    }

    /** 边界：章号递增但跳号，不算断裂（缺章号由 unnumbered 支路记）。 */
    @Test
    fun increasingWithGapIsNotBroken() {
        val outcome = SplitContract.split(
            listOf(
                RawChapter(1, "甲", 300, TitleStyle.CHAPTER),
                RawChapter(3, "乙", 300, TitleStyle.CHAPTER),
            ),
        )
        assertFalse(outcome.continuityBroken)
    }

    /** 边界：下限 <=0 视为未就绪，不做太短归并。 */
    @Test
    fun nonPositiveMinLengthDisablesShortMerge() {
        val outcome = SplitContract.split(
            listOf(RawChapter(1, "短章", 10, TitleStyle.CHAPTER)),
            minChapterLength = 0,
        )
        assertFalse(outcome.chapters[0].tooShort)
    }

    /** 正常：两段切片首尾相接，区间干净无标记。 */
    @Test
    fun validatorCleanSequence() {
        val result = Validator.validate(
            listOf(
                Slice(0, 0, 100, "甲"),
                Slice(1, 100, 200, "乙"),
            ),
            totalLength = 200,
        )
        result.slices.forEach {
            assertFalse(it.overlap)
            assertFalse(it.emptyChapter)
            assertFalse(it.orderBroken)
        }
    }

    /** 非法输入：第二章起点压进前章区间，标 overlap 并钳回前章终点。 */
    @Test
    fun overlapClampedToPredecessorEnd() {
        val result = Validator.validate(
            listOf(
                Slice(0, 0, 100, "甲"),
                Slice(1, 80, 180, "乙"),
            ),
            totalLength = 200,
        )
        val second = result.slices[1]
        assertTrue(second.overlap)
        assertEquals(100, second.start)
    }

    /** 非法输入：终点越出全书长度，标 overlap 并钳回全书终点。 */
    @Test
    fun outOfRangeEndClamped() {
        val result = Validator.validate(
            listOf(Slice(0, 0, 200, "甲")),
            totalLength = 150,
        )
        val slice = result.slices[0]
        assertTrue(slice.overlap)
        assertEquals(150, slice.end)
    }

    /** 边界：起点等于终点的空章单列保留，标 emptyChapter 不丢弃。 */
    @Test
    fun emptyChapterRetained() {
        val result = Validator.validate(
            listOf(
                Slice(0, 0, 50, "甲"),
                Slice(1, 50, 50, ""),
            ),
            totalLength = 50,
        )
        assertEquals(2, result.slices.size)
        assertTrue(result.slices[1].emptyChapter)
    }

    /** 非法输入：章序号未递增，标 orderBroken。 */
    @Test
    fun orderBrokenOnNonMonotonicOrdinal() {
        val result = Validator.validate(
            listOf(
                Slice(1, 0, 50, "甲"),
                Slice(1, 50, 100, "乙"),
            ),
            totalLength = 100,
        )
        assertTrue(result.slices[1].orderBroken)
        assertFalse(result.slices[0].orderBroken)
    }

    /** 对账：统计器逐项累加 tooShort/unnumbered/overlap/emptyChapter，平均章长按章摊。 */
    @Test
    fun statsRecordFlagsSeparatelyAndAverage() {
        val recorder = ChapterStatsRecorder()
        val outcome = SplitContract.split(
            listOf(
                RawChapter(1, "长章", 300, TitleStyle.CHAPTER),
                RawChapter(null, "短残", 50, TitleStyle.CHAPTER),
            ),
        )
        outcome.chapters.forEach { recorder.record(it) }
        val validation = Validator.validate(
            listOf(
                Slice(0, 0, 300, "甲"),
                Slice(1, 290, 340, "乙"),
            ),
            totalLength = 340,
        )
        validation.slices.forEach { recorder.record(it) }

        val stats = recorder.snapshot()
        assertEquals(2L, stats.chapterCount)
        assertEquals(1L, stats.tooShortCount)
        assertEquals(1L, stats.unnumberedCount)
        assertEquals(1L, stats.overlapCount)
        assertEquals(0L, stats.emptyChapterCount)
        assertEquals(200.0, stats.avgLength, 1e-9)
    }

    /** 对账：空记录基线六项归零，平均章长不除零。 */
    @Test
    fun emptyStatsBaseline() {
        assertEquals(0L, ChapterStats.Empty.chapterCount)
        assertEquals(0.0, ChapterStats.Empty.avgLength, 1e-9)
        val fresh = ChapterStatsRecorder().snapshot()
        assertEquals(0.0, fresh.avgLength, 1e-9)
    }
}
