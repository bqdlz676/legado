package io.legado.app.core.a2.pagestat2

/**
 * 三态标记（包内自声明，不跨包引用）：
 *
 * - [PLAIN] 容量与落版口径正常，无推定、无钳制、无非法。
 * - [ASSUMED] 行距缺省按字号 1.5 倍推定；落版结论带推定色彩。
 * - [CLAMPED] 负边距钳到 0；行数越出上下限被钳回 [minLines, maxLines]。
 * - [INVALID] 页高 / 字号非正、行数上下限倒挂；容量兜底 0，不参与正式分页。
 */
enum class PageMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 溢出一行的伸缩策略：
 *
 * - [FIT] 容量内排下，不动版式。
 * - [SHRINK_SPACING] 压缩行距 / 字号把多出的一行塞回本页。
 * - [PUSH_NEXT] 多出的行推到下一页。
 */
enum class OverflowPolicy2 { FIT, SHRINK_SPACING, PUSH_NEXT }

/**
 * 分页度量入参（不可变）。
 *
 * @param fontSizePx 字号 px；非正判 INVALID
 * @param lineHeightPx 单行行高 px（含行距）；非正或过小按字号推定
 * @param marginTopPx 页上边距 px；负值钳到 0
 * @param marginBottomPx 页下边距 px；负值钳到 0
 * @param minLines 页内行数下限
 * @param maxLines 页内行数上限；小于下限判 INVALID
 */
data class PageMetrics2(
    val fontSizePx: Float,
    val lineHeightPx: Float,
    val marginTopPx: Float,
    val marginBottomPx: Float,
    val minLines: Int,
    val maxLines: Int,
)

/**
 * 单页容量回执。
 *
 * @param linesPerPage 每页可排行数；非法兜底 0
 * @param usableHeightPx 扣过边距后的可用高 px
 * @param lineHeightPx 实际采用的单行行高 px（推定后口径）
 * @param overflowPolicy 多出一行时的伸缩策略
 * @param mark 三态标记
 */
data class PageCapacity2(
    val linesPerPage: Int,
    val usableHeightPx: Float,
    val lineHeightPx: Float,
    val overflowPolicy: OverflowPolicy2,
    val mark: PageMark2,
)

/**
 * 落版决策回执：期望行数对照容量，给出溢出行数与伸缩动作。
 *
 * @param desiredLines 本页期望排出行数
 * @param capacityLines 容量行数
 * @param overflowLines 溢出行数（期望 - 容量，不为负）
 * @param action 伸缩动作
 * @param mark 三态标记
 */
data class FitDecision2(
    val desiredLines: Int,
    val capacityLines: Int,
    val overflowLines: Int,
    val action: OverflowPolicy2,
    val mark: PageMark2,
)
