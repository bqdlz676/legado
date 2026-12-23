package io.legado.app.core.host.tablefold

/**
 * 合并单元格展开模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径：按列自上而下继承——显式标记「同上」触发继承并记 inherited；空串沿用上格值但不记继承；
 * 每格保留溯源坐标（值最初确立的行列），顶格无来源可继承时记未解析计数。
 */

/**
 * 展开后的单元格。
 *
 * @property text 展开后的文本；无来源可继承时为空串。
 * @property originRow 溯源行 0 起下标。
 * @property originCol 溯源列 0 起下标。
 * @property inherited 是否由显式「同上」标记继承而来。
 */
data class FoldedCell(
    val text: String,
    val originRow: Int,
    val originCol: Int,
    val inherited: Boolean,
)

/**
 * 待展开表帧：原始字符串行表。
 *
 * @property rows 数据行，每行为原始字符串单元格表。
 */
data class FoldTable(
    val rows: List<List<String>>,
)

/**
 * 展开事件回执集合。
 */
sealed interface FoldEvent {

    /** 输入一次表帧：[table] 只读，调用时刻 [nowMs] 由外部传入。 */
    data class Probe(
        val table: FoldTable,
        val nowMs: Long,
    ) : FoldEvent

    /** 展开结果回执：[cells] 为逐格展开表，[unresolved] 为无来源可继承的格数。 */
    data class Result(
        val cells: List<List<FoldedCell>>,
        val unresolved: Int,
    ) : FoldEvent
}
