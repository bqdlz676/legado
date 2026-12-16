package io.legado.app.core.text.layout.symmetry

/**
 * 对开规格：左右页宽、内侧书沟、行高、书写方向。
 *
 * 为什么页宽与行高 / 书沟分开判坏：页宽 ≤0 是版面根本不存在，判 [invalid]，下游对齐
 * 直接退零偏移兜底；行高、书沟的非正输入不致版面作废，钳到最小可用值并留 [clamped]，
 * 避免基线步长除零、内侧负缩进。两类标记正交，坏规格也照常归一化。
 *
 * @property leftW 左页宽（px）；≤0 判 invalid。
 * @property rightW 右页宽（px）；≤0 判 invalid。
 * @property innerGutterPx 两页内侧书沟宽（px）；<0 钳 0 标 clamped。
 * @property lineHeightPx 正文行高（px）；≤0 钳 1 标 clamped。
 * @property vertical 竖排 true / 横排 false；竖排时页码对齐轴换 x。
 */
data class SpreadSpec(
    val leftW: Int,
    val rightW: Int,
    val innerGutterPx: Int,
    val lineHeightPx: Int,
    val vertical: Boolean,
) {
    /** 页宽非正即坏规格：不参与对齐求解，下游给零偏移兜底。 */
    val invalid: Boolean = leftW <= 0 || rightW <= 0

    /** 行高钳后值：≤0 落 1，保证基线步长与可注入上限可除、不为零。 */
    val lineHeight: Int = if (lineHeightPx <= 0) 1 else lineHeightPx

    /** 书沟钳后值：<0 落 0，内侧不留负间隙。 */
    val gutter: Int = if (innerGutterPx < 0) 0 else innerGutterPx

    /** 行高或书沟被钳过任一即 true；与 [invalid] 正交，供统计与上层告警。 */
    val clamped: Boolean = lineHeightPx <= 0 || innerGutterPx < 0
}
