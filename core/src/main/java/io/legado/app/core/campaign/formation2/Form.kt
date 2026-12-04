package io.legado.app.core.campaign.formation2

/**
 * 军阵行列编排结果快照。
 *
 * @param soldiers 实际入列兵力；empty 时为 0
 * @param cols 面宽（列数）；empty 时为 0
 * @param rows 排成的行数；empty 时为 0
 * @param lastRowCount 末行实有人数；末行满编时等于 cols
 * @param empty 兵力为 0 的空阵标记
 */
data class FormOutcome(
    val soldiers: Int,
    val cols: Int,
    val rows: Int,
    val lastRowCount: Int,
    val empty: Boolean,
)

/**
 * 军阵编排器：给定兵力与面宽排成行×列，余数补末行。
 *
 * 口径与兜底：
 * - 兵力 0 判 empty，行列全零，不参与后续翼侧切分。
 * - 面宽 ≤0 兜底为 1 列（脏宽度不抛异常，单列成纵队）。
 * - 余数 = 兵力 mod 面宽；末行人数 = 余数，余数为 0 时末行满编。
 */
object Form {

    /**
     * 编排兵力。
     *
     * @param soldiers 兵力人数；负数按 0 计
     * @param width 面宽（每行列数）；非正兜底为 1
     */
    fun arrange(soldiers: Int, width: Int): FormOutcome {
        val men = if (soldiers > 0) soldiers else 0
        if (men == 0) return FormOutcome(0, 0, 0, 0, empty = true)
        val cols = if (width > 0) width else 1
        val rows = (men + cols - 1) / cols
        val last = men - (rows - 1) * cols
        return FormOutcome(men, cols, rows, last, empty = false)
    }
}
