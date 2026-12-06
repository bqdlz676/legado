package io.legado.app.core.a11y.deepen.touch

/**
 * 待校验触达目标（不可变）：原始尺寸以 px 留存，校验层只换算、只回报，绝不回写原尺寸。
 *
 * 为什么原始 px 不被改动：触达达标判定是建议性结论，实际缩放由布局层另行决策；
 * 本层若回写尺寸，对账时无法区分「原设计值」与「建议值」。
 */
data class TouchTarget(
    /** 目标唯一标识，回报与留痕回源靠它。 */
    val id: String,
    /** 可读名称，供上层朗读 / 展示。 */
    val label: String,
    /** 原始宽度（px）；NaN / 负值记非法输入。 */
    val widthPx: Float,
    /** 原始高度（px）；NaN / 负值记非法输入。 */
    val heightPx: Float,
)
