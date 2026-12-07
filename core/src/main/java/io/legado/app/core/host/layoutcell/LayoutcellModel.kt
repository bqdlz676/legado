package io.legado.app.core.host.layoutcell

/** 栅格落位模型：纯 JVM 纯数据，本包独立声明记录、事件与四态，不引用其他 host 包。 */

/**
 * 一行栅格落位：[rowIndex] 行号（从 0 起）；[xStart]/[xEnd] 字宽起止（整数坐标，含/不含）；
 * [yTop]/[yBottom] 纵向起止（整数坐标）；[lineWidth] 本行字宽跨度。
 */
data class CellRow(
    val rowIndex: Int,
    val xStart: Int,
    val xEnd: Int,
    val yTop: Int,
    val yBottom: Int,
    val lineWidth: Int,
)

/**
 * 落位快照：[rows] 行序列；[rowCount] 行数；[totalHeight] 累计纵向高度；
 * [maxX] 最大右端点；[lineHeight] 行高；[overflow] 出现过越出版心宽的行；[configured] 阈值已定义。
 */
data class CellState(
    val rows: List<CellRow>,
    val rowCount: Int,
    val totalHeight: Int,
    val maxX: Int,
    val lineHeight: Int,
    val overflow: Boolean,
    val configured: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [LayoutcellHost]。 */
sealed interface CellEvent {
    /** 定义行高 [lineHeight] 与版心宽 [pageWidth]；任一非正落 Failed。 */
    data class Define(val lineHeight: Int, val pageWidth: Int, val nowMs: Long) : CellEvent

    /** 喂入一行字宽起止 [xStart]/[xEnd]；负值或倒置落 Failed。nowMs 仅作入参。 */
    data class FeedRow(val xStart: Int, val xEnd: Int, val nowMs: Long) : CellEvent

    /** 收口落位：无行时保持 Empty。 */
    data class Close(val nowMs: Long) : CellEvent

    /** 复位：清空行序列（统计计数不清零）。 */
    data object Reset : CellEvent
}

/** 本包内收口标记：PLAIN 常规；OVERFLOW 越出版心宽；EMPTY 尚无行；INVALID 参数非法；OFF 阈值未定义。 */
enum class CellMark {
    PLAIN,
    OVERFLOW,
    EMPTY,
    INVALID,
    OFF,
}

/** 宿主显式四态：Ready 常规；Degraded 出现越版心行；Empty 阈值未定义或尚无行；Failed 参数非法。 */
sealed interface CellStage {

    data object Ready : CellStage

    data object Degraded : CellStage

    data object Empty : CellStage

    data object Failed : CellStage
}
