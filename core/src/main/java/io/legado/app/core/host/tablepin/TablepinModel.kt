package io.legado.app.core.host.tablepin

/** 单列吸附结果：列号、相对视口左偏移、是否仍可见；冻结列始终可见。 */
data class PinnedColumn(
    val index: Int,
    val offsetX: Int,
    val visible: Boolean,
)

/**
 * 表头吸附快照。
 * headerOffsetY 为表头纵向固定位置；slippedColumns 为已完全滑出视口的非冻结列号；
 * frozenColumns 为冻结列号区间，不参与滑出计算。
 */
data class PinState(
    val headerOffsetY: Int,
    val headerPinned: Boolean,
    val columns: List<PinnedColumn>,
    val slippedColumns: List<Int>,
    val frozenColumns: List<Int>,
    val nowMs: Long,
)

/** 事件封闭集合：滚动一帧 / 复位。 */
sealed interface TablepinEvent {
    /** 按纵向偏移 scrollOffsetY、横向偏移 scrollOffsetX 与各列宽度计算吸附；前 frozenCount 列冻结。 */
    data class Scroll(
        val scrollOffsetY: Int,
        val scrollOffsetX: Int,
        val columnWidths: List<Int>,
        val frozenCount: Int,
        val nowMs: Long,
    ) : TablepinEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : TablepinEvent
}

/** 处置标记：PLAIN 未校正；CLAMPED 负偏移归零；FAILED 脏数据；REJECTED 失败后拒收。 */
enum class TablepinMark { PLAIN, CLAMPED, FAILED, REJECTED }

/** 宿主显式四态：Ready 正常吸附；Degraded 负偏移被夹回；Empty 无列；Failed 输入非法。 */
enum class TablepinStage { Ready, Degraded, Empty, Failed }
