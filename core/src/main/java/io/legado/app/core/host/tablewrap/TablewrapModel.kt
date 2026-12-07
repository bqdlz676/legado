package io.legado.app.core.host.tablewrap

/** 断行产物：单行文本与该行占用的单位宽度（半角记 1，全角记 2）。 */
data class WrapLine(val text: String, val units: Int)

/**
 * 单元格断行结果。
 * lineCount 为实际折出的行数；truncated 表示行数超过上限被截断，
 * 仍保留已折出的行，不用 null 兜底。
 */
data class WrappedCell(
    val lineCount: Int,
    val lines: List<WrapLine>,
    val truncated: Boolean,
)

/** 断行快照；entries 按断行先后追加，最新一批在末位。 */
data class WrapState(
    val entries: List<WrappedCell>,
    val nowMs: Long,
)

/** 事件封闭集合：折一个单元格 / 复位。 */
sealed interface TablewrapEvent {
    /** 按列宽单位 columnUnits 折文本，行数上限 maxLines；超限记截断。 */
    data class Wrap(
        val text: String,
        val columnUnits: Int,
        val maxLines: Int,
        val nowMs: Long,
    ) : TablewrapEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : TablewrapEvent
}

/** 处置标记：PLAIN 未超行；TRUNCATED 超行截断；FAILED 脏数据；REJECTED 失败后拒收。 */
enum class TablewrapMark { PLAIN, TRUNCATED, FAILED, REJECTED }

/** 宿主显式四态：Ready 行数达标；Degraded 超行截断；Empty 空文本；Failed 输入非法。 */
enum class TablewrapStage { Ready, Degraded, Empty, Failed }
