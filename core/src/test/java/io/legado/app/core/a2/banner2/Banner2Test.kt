package io.legado.app.core.a2.banner2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * banner2 三件（Flag / Array / BannerStats）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：尊卑序值越小越尊；序值重复标 tie 并稳定保持入列序；空白旗
 * 标 blank 占位不丢弃；行列 ≤0 判 invalid 取 1；越界标 overflow 并等比压缩间距；
 * 密度按阵列逐条摊平均。每条用例标注「改坏哪条规则会让它红」。
 */
class Banner2Test {

    /** 正常：旗按尊卑序值升序排列，小者在前。 */
    @Test
    fun flagsSortedByRankAscending() {
        val roster = FlagRoster.order(
            listOf(FlagInput("右", 3), FlagInput("中军", 1), FlagInput("左", 2)),
        )
        assertEquals(listOf("中军", "左", "右"), roster.map { it.label })
    }

    /** 并列：序值重复的旗都标 tie，且保持入列先后不二次重排。 */
    @Test
    fun equalRankTiedKeepsInputOrder() {
        val roster = FlagRoster.order(
            listOf(FlagInput("甲", 2), FlagInput("乙", 2), FlagInput("丙", 1)),
        )
        assertEquals(listOf("丙", "甲", "乙"), roster.map { it.label })
        assertFalse(roster[0].tie)
        assertTrue(roster[1].tie)
        assertTrue(roster[2].tie)
        assertEquals(1, roster[1].stableIndex)
        assertEquals(2, roster[2].stableIndex)
    }

    /** 占位：旗面无字标 blank，但仍留在编排清单里不被丢弃。 */
    @Test
    fun blankFlagRetainedInRoster() {
        val roster = FlagRoster.order(listOf(FlagInput("", 1), FlagInput("旗", 2)))
        assertEquals(2, roster.size)
        assertTrue(roster[0].blank)
        assertFalse(roster[1].blank)
    }

    /** 正常：空白与并列可以同时成立，两个标记互不遮蔽。 */
    @Test
    fun blankAndTieCoexist() {
        val roster = FlagRoster.order(listOf(FlagInput("  ", 2), FlagInput("旗", 2)))
        assertEquals(2, roster.size)
        assertTrue(roster[0].blank)
        assertTrue(roster[0].tie)
        assertTrue(roster[1].tie)
    }

    /** 正常：方阵槽位等于行数乘列数，坐标按间距均布。 */
    @Test
    fun squareArrayFillsGridSlots() {
        val result = ArrayPlanner.plan(
            rows = 2, cols = 3, gap = 2.0,
            type = FormationType.SQUARE, limitX = 100.0, limitY = 100.0,
        )
        assertFalse(result.invalid)
        assertFalse(result.overflow)
        assertEquals(6, result.slots.size)
        assertEquals(2.0, result.gap, 1e-9)
        assertEquals(4.0, result.slots.last().x, 1e-9)
    }

    /** 非法输入：行数 ≤0 判 invalid，兜底取 1 行。 */
    @Test
    fun nonPositiveRowsFallBackToOne() {
        val result = ArrayPlanner.plan(
            rows = 0, cols = 3, gap = 2.0,
            type = FormationType.SQUARE, limitX = 100.0, limitY = 100.0,
        )
        assertTrue(result.invalid)
        assertEquals(1, result.rows)
        assertEquals(3, result.cols)
    }

    /** 非法输入：列数 ≤0 判 invalid，兜底取 1 列。 */
    @Test
    fun nonPositiveColsFallBackToOne() {
        val result = ArrayPlanner.plan(
            rows = 3, cols = -2, gap = 2.0,
            type = FormationType.SQUARE, limitX = 100.0, limitY = 100.0,
        )
        assertTrue(result.invalid)
        assertEquals(3, result.rows)
        assertEquals(1, result.cols)
    }

    /** 越界：名义边界超出沙盘，标 overflow 并等比压缩间距，全部槽位仍保留。 */
    @Test
    fun overflowArrayCompressedProportionally() {
        val result = ArrayPlanner.plan(
            rows = 2, cols = 3, gap = 2.0,
            type = FormationType.SQUARE, limitX = 3.0, limitY = 3.0,
        )
        assertTrue(result.overflow)
        assertTrue(result.compressed)
        assertEquals(6, result.slots.size)
        assertEquals(1.5, result.gap, 1e-9)
        assertTrue(result.slots.all { it.x <= 3.0 + 1e-9 && it.y <= 3.0 + 1e-9 })
    }

    /** 正常：边界内阵列不溢出、不压缩。 */
    @Test
    fun withinBoundsNoCompression() {
        val result = ArrayPlanner.plan(
            rows = 2, cols = 2, gap = 1.0,
            type = FormationType.SQUARE, limitX = 5.0, limitY = 5.0,
        )
        assertFalse(result.overflow)
        assertFalse(result.compressed)
        assertEquals(1.0, result.gap, 1e-9)
    }

    /** 阵型：雁行前宽后窄，逐行递减到保底一列。 */
    @Test
    fun wildGooseTapersRearward() {
        val result = ArrayPlanner.plan(
            rows = 3, cols = 3, gap = 1.0,
            type = FormationType.WILD_GOOSE, limitX = 100.0, limitY = 100.0,
        )
        val byRow = result.slots.groupBy { it.row }.map { it.value.size }
        assertEquals(listOf(3, 2, 1), byRow)
    }

    /** 阵型：鱼鳞前窄后宽，首行保底一列。 */
    @Test
    fun scaleFishTapersForward() {
        val result = ArrayPlanner.plan(
            rows = 3, cols = 3, gap = 1.0,
            type = FormationType.SCALE_FISH, limitX = 100.0, limitY = 100.0,
        )
        val byRow = result.slots.groupBy { it.row }.map { it.value.size }
        assertEquals(listOf(1, 2, 3), byRow)
    }

    /** 非法输入：间距 ≤0 兜底取默认 1.0，不产生负坐标。 */
    @Test
    fun nonPositiveGapFallsBackToDefault() {
        val result = ArrayPlanner.plan(
            rows = 2, cols = 2, gap = 0.0,
            type = FormationType.SQUARE, limitX = 100.0, limitY = 100.0,
        )
        assertEquals(ArrayPlanner.DEFAULT_GAP, result.gap, 1e-9)
        assertTrue(result.slots.all { it.x >= 0.0 && it.y >= 0.0 })
    }

    /** 正常：统计累计旗数、空白、并列、越界与非法计数，密度按阵列摊平均。 */
    @Test
    fun recorderAggregatesFlagsAndDensity() {
        val recorder = BannerStatsRecorder()
        val flags = listOf(BannerFlag("", 2, blank = true, tie = true, stableIndex = 0))
        val array = ArrayPlanner.plan(
            rows = 1, cols = 2, gap = 1.0,
            type = FormationType.SQUARE, limitX = 0.0, limitY = 0.0,
        )
        recorder.record(flags, array)
        val stats = recorder.snapshot()
        assertEquals(1, stats.flagCount)
        assertEquals(1, stats.blankCount)
        assertEquals(1, stats.tieCount)
        assertEquals(0.5, stats.avgDensity, 1e-9)
    }

    /** 边界：无记录快照归零，密度为 0，不除零。 */
    @Test
    fun emptyRecorderIsZeroBaseline() {
        val stats = BannerStatsRecorder().snapshot()
        assertEquals(0, stats.flagCount)
        assertEquals(0.0, stats.avgDensity, 1e-9)
    }
}
