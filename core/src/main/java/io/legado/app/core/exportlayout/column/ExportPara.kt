package io.legado.app.core.exportlayout.column

/**
 * 导出版式·分栏段落模型：段是「不跨栏」硬约束的最小单位。
 *
 * 为什么以段而不是以行为约束单位：分栏时段一旦被拦腰切断，阅读上属于版式事故；
 * 本层先按整段归栏，装不下才走降级留痕，行级切分只作为兜底路径。
 *
 * @property id 段序号（稳定标识，回执留痕时回指用）。
 * @property lineCount 段占整行数；段不跨栏时整体随段落栏。
 * @property charCount 段字数；守恒对照用。
 */
data class ExportPara(
    val id: Int,
    val lineCount: Int,
    val charCount: Int,
)

/** 分栏模式：单栏通排 / 双栏并置。 */
enum class ColumnMode {
    Single, Double
}
