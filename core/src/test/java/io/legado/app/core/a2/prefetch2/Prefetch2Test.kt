package io.legado.app.core.a2.prefetch2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * prefetch2 三件（Window / Prize / PrefetchStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：前后各 N 章圈定候选；N ≤0 或坐标越界判 invalid；
 * 越界下标钳回首末章标 clamped；钳完为空标 emptyWindow；优先级 下一章 > 上一章
 * > 远处，已缓存标 cached 退尾部；统计计数与平均窗口章数逐项对账。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Prefetch2Test {

    /** 正常：中章前后各一章，候选为后一章与前一章，偏移带符号。 */
    @Test
    fun windowCenteredTakesBothSides() {
        val result = Window.build(currentIndex = 2, totalChapters = 5, radius = 1)
        assertFalse(result.invalid)
        assertFalse(result.clamped)
        assertFalse(result.emptyWindow)
        assertEquals(2, result.chapters.size)
        assertEquals(3, result.chapters[0].index)
        assertEquals(1, result.chapters[0].offset)
        assertEquals(1, result.chapters[1].index)
        assertEquals(-1, result.chapters[1].offset)
    }

    /** 正常：半径 2 时前后各取两章，次序先顺翻侧后回翻侧。 */
    @Test
    fun windowRadiusTwoListsFourCandidates() {
        val result = Window.build(currentIndex = 2, totalChapters = 6, radius = 2)
        assertEquals(4, result.chapters.size)
        assertEquals(listOf(3, 4, 1, 0), result.chapters.map { it.index })
    }

    /** 边界：首章无前侧候选，越界钳到首章并标 clamped，当前章不进窗口。 */
    @Test
    fun windowAtLeadingEdgeClamped() {
        val result = Window.build(currentIndex = 0, totalChapters = 4, radius = 2)
        assertTrue(result.clamped)
        assertFalse(result.invalid)
        assertEquals(listOf(1, 2), result.chapters.map { it.index })
    }

    /** 边界：末章无后侧候选，越界钳到末章并标 clamped。 */
    @Test
    fun windowAtTrailingEdgeClamped() {
        val result = Window.build(currentIndex = 3, totalChapters = 4, radius = 2)
        assertTrue(result.clamped)
        assertEquals(listOf(2, 1), result.chapters.map { it.index })
    }

    /** 边界：全书仅当前一章，钳完候选为空，标 emptyWindow。 */
    @Test
    fun windowSingleChapterIsEmpty() {
        val result = Window.build(currentIndex = 0, totalChapters = 1, radius = 3)
        assertTrue(result.emptyWindow)
        assertTrue(result.clamped)
        assertEquals(0, result.chapters.size)
    }

    /** 非法输入：半径 ≤0 构不成窗口，判 invalid 且不留候选。 */
    @Test
    fun nonPositiveRadiusIsInvalid() {
        val zero = Window.build(currentIndex = 2, totalChapters = 5, radius = 0)
        assertTrue(zero.invalid)
        assertTrue(zero.emptyWindow)
        val negative = Window.build(currentIndex = 2, totalChapters = 5, radius = -1)
        assertTrue(negative.invalid)
    }

    /** 非法输入：全书章数 ≤0 或当前章越界，判 invalid。 */
    @Test
    fun outOfRangeCoordinatesAreInvalid() {
        assertTrue(Window.build(currentIndex = 0, totalChapters = 0, radius = 1).invalid)
        assertTrue(Window.build(currentIndex = -1, totalChapters = 5, radius = 1).invalid)
        assertTrue(Window.build(currentIndex = 5, totalChapters = 5, radius = 1).invalid)
    }

    /** 正常：优先级下一章高于上一章，上一章高于远处同章兜底。 */
    @Test
    fun prizeOrdersNextPrevFar() {
        val result = Prize.rank(
            candidates = listOf(4, 0, 2),
            cached = emptySet(),
            currentIndex = 2,
        )
        assertEquals(3, result.entries.size)
        assertEquals(PreferSide.FORWARD, result.entries[0].side)
        assertEquals(PreferSide.BACKWARD, result.entries[1].side)
        assertEquals(PreferSide.FAR, result.entries[2].side)
        assertTrue(result.entries[0].score > result.entries[1].score)
        assertTrue(result.entries[1].score > result.entries[2].score)
    }

    /** 正常：同方位内越近评分越高，距离衰减生效。 */
    @Test
    fun prizeNearerBeatsFartherSameSide() {
        val result = Prize.rank(
            candidates = listOf(3, 4),
            cached = emptySet(),
            currentIndex = 2,
        )
        assertEquals(3, result.entries[0].index)
        assertTrue(result.entries[0].score > result.entries[1].score)
    }

    /** 正常：已缓存候选标 cached 退到序列尾部，命中计数单列。 */
    @Test
    fun prizeCachedEntriesSinkToTail() {
        val result = Prize.rank(
            candidates = listOf(3, 1),
            cached = setOf(3),
            currentIndex = 2,
        )
        assertEquals(2, result.entries.size)
        val cachedEntry = result.entries.first { it.cached }
        val activeEntry = result.entries.first { !it.cached }
        assertEquals(1, activeEntry.index)
        assertEquals(3, cachedEntry.index)
        assertEquals(1L, result.cachedCount)
    }

    /** 对账：窗口计数逐项累加，平均章数按合法窗口摊。 */
    @Test
    fun statsRecordWindowFlagsAndAverage() {
        val recorder = PrefetchStatsRecorder()
        recorder.recordWindow(Window.build(2, 5, 1))
        recorder.recordWindow(Window.build(0, 4, 2))
        recorder.recordWindow(Window.build(0, 1, 3))
        recorder.recordWindow(Window.build(2, 5, 0))
        recorder.recordPrize(Prize.rank(listOf(3, 1), cached = setOf(3), currentIndex = 2))

        val stats = recorder.snapshot()
        assertEquals(4L, stats.prefetchRuns)
        // 贴边两窗（首章无前侧、单章贴边）都发生过钳制，共 2 次。
        assertEquals(2L, stats.clampedCount)
        assertEquals(1L, stats.emptyWindowCount)
        assertEquals(1L, stats.invalidCount)
        assertEquals(1L, stats.cachedCount)
        // 三个合法窗口章数 2 + 2 + 0，摊下来平均 4/3。
        assertEquals(4.0 / 3.0, stats.avgWindowChapters, 1e-9)
    }

    /** 对账：空基线六项归零；零合法记录时平均章数不除零。 */
    @Test
    fun statsEmptyBaseline() {
        assertEquals(0L, PrefetchStats.Empty.prefetchRuns)
        assertEquals(0.0, PrefetchStats.Empty.avgWindowChapters, 1e-9)
        val fresh = PrefetchStatsRecorder().snapshot()
        assertEquals(0L, fresh.prefetchRuns)
        assertEquals(0.0, fresh.avgWindowChapters, 1e-9)
    }
}
