package io.legado.app.core.text.layout.compose

import io.legado.app.core.text.layout.floatbox.FloatRect
import io.legado.app.core.text.layout.footnote.PlacedNote

/**
 * 单字落点：字符 + 行内起点 x + 字身宽；y 轴归 [PlacedLine]，本件不持纵向坐标。
 *
 * 为什么逐字落 x/width：渲染层只需按坐标贴字形，不再回查断行 / 对齐内核；字距与
 * 两端对齐拉伸量已经折进相邻字的 x 与尾随间隙，渲染层不二次分配。
 */
data class CharPlacement(
    val char: Char,
    val x: Double,
    val width: Double,
)

/**
 * 一行落版：原文半开区间 + 顶 y + 行高 + 逐字落点 + 拉伸标记。
 *
 * @property text 行文本，由原文区间直摘，内核不补不删。
 * @property start 原文半开区间下界（含）。
 * @property end 原文半开区间上界（不含）。
 * @property y 本行顶 y（正文区坐标，相对本页顶部）。
 * @property height 本行高（格）。
 * @property chars 逐字落点，顺序与原文一致。
 * @property stretched 本行是否被两端对齐拉伸过；段尾行 / 单字行恒为 false。
 */
data class PlacedLine(
    val text: String,
    val start: Int,
    val end: Int,
    val y: Double,
    val height: Double,
    val chars: List<CharPlacement>,
    val stretched: Boolean,
)

/**
 * 已落版图文占位：矩形 + 命中行序号 + 是否顺延。
 *
 * @property rect 实际占位矩形；未落版记 null（顺延到后续页再试，本页不压字）。
 * @property rowOrdinal 命中行在本页行列中的序号；未落版记 null。
 * @property deferred 占位晚于首个候选行落版（顺延落版）；未落版同样置 true。
 */
data class PlacedFloat(
    val rect: FloatRect?,
    val rowOrdinal: Int?,
    val deferred: Boolean,
)

/**
 * 一页落版计划：行序列 + 占位 + 脚注 + 原文锚点区间。
 *
 * @property pageIndex 页序号，0 起，按落版顺序递增。
 * @property lines 本页行列，顺序与原文一致。
 * @property floats 本页已落 / 顺延占位。
 * @property footnotes 本页脚落位的注；注文原样不切。
 * @property anchorRange 本页覆盖的原文下标闭区间；空页记 [IntRange.EMPTY]。
 */
data class PagePlan(
    val pageIndex: Int,
    val lines: List<PlacedLine>,
    val floats: List<PlacedFloat>,
    val footnotes: List<PlacedNote>,
    val anchorRange: IntRange,
)

/**
 * 一次合成的最终版面：UI 只遍历 [pages] 按坐标绘制，不反向调用任何排版内核。
 */
data class RenderPlan(val pages: List<PagePlan>)
