package io.legado.app.core.exportlayout.column

/**
 * 导出版式·一栏落版结果：归入本段序列 + 栏高画像。
 *
 * @property index 栏序号（0 起）。
 * @property paras 落入本栏的段；非兜底路径下段完整不跨栏。
 */
data class ExportColumnSlot(
    val index: Int,
    val paras: List<ExportPara>,
) {
    /** 栏高（整行数）。 */
    val lineCount: Int get() = paras.sumOf { it.lineCount }

    /** 栏内字数。 */
    val charCount: Int get() = paras.sumOf { it.charCount }
}

/**
 * 分栏回执：栏槽 + 留痕 + 均衡画像；不可变。
 *
 * 为什么均衡差单独成字段：双栏观感看两栏高差，回执显式带 [heightGap] 供上层核对，
 * 不必再翻两栏行高反推。
 */
data class ColumnPlan(
    val mode: ColumnMode,
    val slots: List<ExportColumnSlot>,
    val traces: List<ColumnTrace>,
    val heightGap: Int,
    val fallback: Boolean,
    val invalid: Boolean,
    val recordedAtMs: Long,
) {
    /** 总段数；守恒对照用。 */
    val totalParas: Int get() = slots.sumOf { it.paras.size }

    /** 总字数；守恒对照用。 */
    val totalChars: Int get() = slots.sumOf { it.charCount }
}
