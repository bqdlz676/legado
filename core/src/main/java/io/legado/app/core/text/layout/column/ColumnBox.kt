package io.legado.app.core.text.layout.column

/**
 * 一个栏矩形（不可变纯数据）：逻辑栏序号 + 左右上下沿，版心坐标系，y 轴向下。
 *
 * 〔区间口径〕半开 `[leftX, rightX) × [topY, bottomY)`：右沿 / 下沿贴线归属相邻矩形，
 * 相邻栏与切分前后段不会在同一边界点重复命中。栏宽由左右沿相减派生，避免构造方
 * 填进自相矛盾的宽值。
 *
 * @property index 逻辑栏序号（0 起；起排方位由 [ColumnOrder] 翻）。
 * @property leftX 左沿 x（含）。
 * @property rightX 右沿 x（不含）。
 * @property topY 上沿 y（含）。
 * @property bottomY 下沿 y（不含）。
 */
data class ColumnBox(
    val index: Int,
    val leftX: Int,
    val rightX: Int,
    val topY: Int,
    val bottomY: Int,
) {

    /** 栏宽（px）。 */
    val widthPx: Int get() = rightX - leftX

    /** 栏高（px）。 */
    val heightPx: Int get() = bottomY - topY

    /** 栏宽 ≤0 判非法；非法矩形不参与命中与跨栏切分。 */
    val invalid: Boolean get() = widthPx <= 0

    /**
     * 点命中：点落在半开区间内且矩形合法；右沿 / 下沿外贴线不命中，区间外不命中。
     */
    fun contains(x: Int, y: Int): Boolean =
        !invalid && x >= leftX && x < rightX && y >= topY && y < bottomY
}
