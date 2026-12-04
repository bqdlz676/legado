package io.legado.app.core.text.layout.inspect

import kotlin.math.abs
import kotlin.math.min

/**
 * 版面观感指标定义与实测口径。
 *
 * 为什么指标与容差分开：体检只负责「算实测值、比容差」，不替排版定死松紧线——
 * 字号、版心宽、中西混排比例不同，容差不同；容差由调用方按书种注入 [Tolerances]。
 * 全部差值单位为像素，不出百分比；单行/无注/单字号等退化情形记 0，不参与越限判定。
 */
enum class Metric {

    /** 版心居中偏差：版心矩形中心相对页面几何中心的水平偏移（px）。 */
    CENTER_OFFSET,

    /** 行距极差：本页最大行高 − 最小行高（px）；不足两行记 0。 */
    LINE_HEIGHT_RANGE,

    /** 左右留白差：|左留白 − 右留白|（px）。 */
    SIDE_MARGIN_GAP,

    /** 注区咬合差：注区高距正文行高整数倍的最近余量（px）；无注区记 0。 */
    NOTE_FIT_GAP,

    /** 字号档数与正文行高差：不同字号个数，以及最大字号与最小字号之差（px）。 */
    FONT_TIER_SPREAD,
}

/**
 * 各指标容差注入位。
 *
 * @property centerOffsetMax 居中偏差上限（px）。
 * @property lineHeightRangeMax 行距极差上限（px）。
 * @property sideMarginGapMax 左右留白差上限（px）。
 * @property noteFitGapMax 注区咬合差上限（px）。
 * @property maxFontTiers 一页允许的字号档数上限。
 * @property fontSpreadMax 最大字号与最小字号之差上限（px）。
 */
data class Tolerances(
    val centerOffsetMax: Float = 2f,
    val lineHeightRangeMax: Float = 2f,
    val sideMarginGapMax: Float = 4f,
    val noteFitGapMax: Float = 1f,
    val maxFontTiers: Int = 3,
    val fontSpreadMax: Float = 4f,
)

/**
 * 单页各指标实测值。
 *
 * @property centerOffset 见 [Metric.CENTER_OFFSET]。
 * @property lineHeightRange 见 [Metric.LINE_HEIGHT_RANGE]。
 * @property sideMarginGap 见 [Metric.SIDE_MARGIN_GAP]。
 * @property noteFitGap 见 [Metric.NOTE_FIT_GAP]。
 * @property fontTierCount 不同字号个数。
 * @property fontSpread 最大字号 − 最小字号（px）。
 */
data class PageMetrics(
    val centerOffset: Float,
    val lineHeightRange: Float,
    val sideMarginGap: Float,
    val noteFitGap: Float,
    val fontTierCount: Int,
    val fontSpread: Float,
) {

    companion object {

        /** 由一页几何摘要折算实测值；纯函数，不改入参。 */
        fun of(page: PageSnapshot): PageMetrics {
            val sideGap = abs(page.marginLeft - page.marginRight)
            val bodyLineHeight = averageLineHeight(page.lineHeights)
            return PageMetrics(
                centerOffset = sideGap / 2f,
                lineHeightRange = lineHeightRange(page.lineHeights),
                sideMarginGap = sideGap,
                noteFitGap = noteFitGap(page.noteAreaHeight, bodyLineHeight),
                fontTierCount = page.fontSizes.size,
                fontSpread = fontSpread(page.fontSizes),
            )
        }

        /** 正文平均行高；无行记 0，供注区咬合折算，避免除零。 */
        private fun averageLineHeight(lineHeights: List<Float>): Float {
            if (lineHeights.isEmpty()) return 0f
            var sum = 0f
            for (h in lineHeights) sum += h
            return sum / lineHeights.size
        }

        /** 行距极差；不足两行无极差可言，记 0。 */
        private fun lineHeightRange(lineHeights: List<Float>): Float {
            if (lineHeights.size < 2) return 0f
            return lineHeights.maxOrNull()!! - lineHeights.minOrNull()!!
        }

        /**
         * 注区咬合差：注区高应落在正文行高的整数倍上；余量取距最近整数倍的差值。
         * 无注区或正文行高非正记 0——注区本就不占行，不存在咬合问题。
         */
        private fun noteFitGap(noteAreaHeight: Float, bodyLineHeight: Float): Float {
            if (noteAreaHeight <= 0f || bodyLineHeight <= 0f) return 0f
            val remainder = noteAreaHeight % bodyLineHeight
            return min(remainder, bodyLineHeight - remainder)
        }

        /** 字号极差；单档字号记 0。 */
        private fun fontSpread(fontSizes: Set<Float>): Float {
            if (fontSizes.size < 2) return 0f
            return fontSizes.maxOrNull()!! - fontSizes.minOrNull()!!
        }
    }
}
