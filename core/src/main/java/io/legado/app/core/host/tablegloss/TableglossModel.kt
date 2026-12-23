package io.legado.app.core.host.tablegloss

/** 注脚落位：表下排版（Below）/ 改走侧栏避让（Side）。 */
enum class GlossPlacement { Below, Side }

/** 单条表注输入：注文长度（字符数）与所挂行号；noteId 仅作溯源标识。 */
data class GlossInput(val noteId: Int, val textLength: Int, val rowIndex: Int)

/**
 * 单条表注判定结果。
 * neededLines 为注文折算所需行数；orderNo 为注号序，按输入顺序从 1 起连续编号，
 * 与落位无关；缺位以默认值收口，不使用 null 兜底。
 */
data class GlossNote(
    val noteId: Int,
    val rowIndex: Int,
    val textLength: Int,
    val neededLines: Int,
    val placement: GlossPlacement,
    val orderNo: Int,
)

/** 表注排布快照；entries 按注号序追加，最新一批在末位。 */
data class GlossState(
    val entries: List<GlossNote>,
    val nowMs: Long,
)

/** 事件封闭集合：整批排布 / 复位，输入收口在 TableglossHost。 */
sealed interface TableglossEvent {
    /** 按表下可用行数 belowLines、每行容字 charsPerLine 排布一批表注。 */
    data class Compile(
        val belowLines: Int,
        val charsPerLine: Int,
        val notes: List<GlossInput>,
        val nowMs: Long,
    ) : TableglossEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : TableglossEvent
}

/** 处置标记：PLAIN 全落表下；SIDE 全改侧栏；DEGRADED 表下侧栏混排；FAILED 脏数据；REJECTED 失败后拒收。 */
enum class TableglossMark { PLAIN, SIDE, DEGRADED, FAILED, REJECTED }

/** 宿主显式四态：Ready 全落表下；Degraded 有注改侧栏；Empty 无注；Failed 输入非法。 */
enum class TableglossStage { Ready, Degraded, Empty, Failed }
