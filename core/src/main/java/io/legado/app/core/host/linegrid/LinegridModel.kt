package io.legado.app.core.host.linegrid

/** 单行网格结论；top / baseline / bottom 均为版心内纵向坐标（纯数值）。 */
data class GridRow(
    val index: Int,
    val top: Float,
    val baseline: Float,
    val bottom: Float,
)

/** 一轮排版的网格快照；contentHeight = 首行下沉 + 行数×行高 + 末行留白。 */
data class GridState(
    val rows: List<GridRow>,
    val contentHeight: Float,
    val nowMs: Long,
)

/** 事件封闭集合：按行高与基线铺行网格 / 复位，输入收口在 LinegridHost。 */
sealed interface LinegridEvent {
    /** 计算 lineCount 行的顶边、基线与底边坐标。 */
    data class Layout(
        val lineCount: Int,
        val lineHeight: Float,
        val baseline: Float,
        val firstDrop: Float,
        val tailSpace: Float,
        val nowMs: Long,
    ) : LinegridEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : LinegridEvent
}

/** 处置标记：PLAIN 正常；DROP_OVER 首行下沉超一行高；TAIL_OVER 末行留白超一行高；FAILED 脏数据。 */
enum class LinegridMark { PLAIN, DROP_OVER, TAIL_OVER, REJECTED, FAILED }

/** 宿主显式四态：Ready / Degraded（下沉或留白超一行）/ Empty（零行）/ Failed（参数非法）。 */
enum class LinegridStage { Ready, Degraded, Empty, Failed }
