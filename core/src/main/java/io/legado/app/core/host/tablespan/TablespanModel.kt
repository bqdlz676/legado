package io.legado.app.core.host.tablespan

/** 合并单元格输入：起点行列、跨行跨列数、标签；标签仅作网格归属标识。 */
data class SpanInput(
    val row: Int,
    val col: Int,
    val rowSpan: Int,
    val colSpan: Int,
    val label: String,
)

/** 网格中一个被占住的单元：归属标签与行列坐标。 */
data class PlacedCell(val row: Int, val col: Int, val label: String)

/** 重叠冲突：同一单元被两个标签先后声明，坐标与双方标签留痕。 */
data class SpanConflict(
    val row: Int,
    val col: Int,
    val firstLabel: String,
    val secondLabel: String,
)

/** 展开后的占位网格：已占单元清单与冲突清单；无冲突时 conflicts 为空表。 */
data class SpanGrid(
    val rows: Int,
    val cols: Int,
    val cells: List<PlacedCell>,
    val conflicts: List<SpanConflict>,
)

/** 展开快照；grids 按批次追加，最新一批在末位。 */
data class SpanState(
    val grids: List<SpanGrid>,
    val nowMs: Long,
)

/** 事件封闭集合：展开一批合并单元格 / 复位。 */
sealed interface TablespanEvent {
    /** 在 rows × cols 网格内展开 spans；越界或非法尺寸判 Failed。 */
    data class Expand(
        val rows: Int,
        val cols: Int,
        val spans: List<SpanInput>,
        val nowMs: Long,
    ) : TablespanEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : TablespanEvent
}

/** 处置标记：PLAIN 无冲突；CONFLICT 存在重叠；FAILED 脏数据；REJECTED 失败后拒收。 */
enum class TablespanMark { PLAIN, CONFLICT, FAILED, REJECTED }

/** 宿主显式四态：Ready 展开无冲突；Degraded 有重叠冲突；Empty 无合并单元；Failed 输入非法。 */
enum class TablespanStage { Ready, Degraded, Empty, Failed }
