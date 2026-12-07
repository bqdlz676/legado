package io.legado.app.core.host.tableread

/**
 * 表格切分模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径：外部传入一段分隔符文本，本层只做按行切分、按分隔符切列、表头与规整列数推断；
 * 行宽不齐时把最短行号交给宿主记 Degraded，不做静默补格。
 */

/**
 * 切出的一行。
 *
 * @property line 源文 1 起行号，便于回链原表；空行已在切分阶段剔除。
 * @property cells 该行按分隔符切出的单元格，保留空位（空串）以保列宽。
 */
data class RawRow(
    val line: Int,
    val cells: List<String>,
)

/**
 * 读表事件回执集合。
 */
sealed interface ReadEvent {

    /** 输入一次待切分文本：[text] 只读，调用时刻 [nowMs] 由外部传入。 */
    data class Probe(
        val text: String,
        val nowMs: Long,
    ) : ReadEvent

    /** 切表结果回执：[rows] 为切出的行，[colCount] 为推断的规整列数，[headerLine] 为表头 1 起行号。 */
    data class Result(
        val rows: List<RawRow>,
        val colCount: Int,
        val headerLine: Int,
    ) : ReadEvent
}
