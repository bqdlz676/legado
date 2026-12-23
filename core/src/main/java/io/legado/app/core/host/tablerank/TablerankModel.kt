package io.legado.app.core.host.tablerank

/**
 * 列语义判别模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径：按列内数值率、日期率、唯一率打分，选出主键列（唯一率最高）与排序列（数值/日期率最高）；
 * 只做字符串与整数判别，不解析真实日期、不做数值换算。
 */

/**
 * 待判别表帧：表头与只读行表。
 *
 * @property headers 列名，与每行单元格一一对应。
 * @property rows 数据行，每行为原始字符串单元格表。
 */
data class TableFrame(
    val headers: List<String>,
    val rows: List<List<String>>,
)

/**
 * 单列判别结果。
 *
 * @property index 列 0 起下标。
 * @property header 列名。
 * @property numericRate 数值单元格占比，0.0–1.0。
 * @property dateRate 日期样式单元格占比，0.0–1.0。
 * @property uniqueRate 去重后占比，0.0–1.0。
 * @property score 综合分 = 0.5×数值率 + 0.3×日期率 + 0.2×唯一率。
 */
data class ColumnScore(
    val index: Int,
    val header: String,
    val numericRate: Double,
    val dateRate: Double,
    val uniqueRate: Double,
    val score: Double,
)

/**
 * 判别事件回执集合。
 */
sealed interface RankEvent {

    /** 输入一次表帧：[frame] 只读，调用时刻 [nowMs] 由外部传入。 */
    data class Probe(
        val frame: TableFrame,
        val nowMs: Long,
    ) : RankEvent

    /** 判别结果回执：[columns] 为逐列打分，[primaryKey] 为主键列 0 起下标，[sortKey] 为排序列 0 起下标。 */
    data class Result(
        val columns: List<ColumnScore>,
        val primaryKey: Int,
        val sortKey: Int,
    ) : RankEvent
}
