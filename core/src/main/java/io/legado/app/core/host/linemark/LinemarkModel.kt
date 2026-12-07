package io.legado.app.core.host.linemark

/** 单条批注线定位结论；needsAvoid=true 表示需避让页眉页脚带或与相邻锚点碰撞。 */
data class MarkPlacement(
    val index: Int,
    val offset: Float,
    val y: Float,
    val needsAvoid: Boolean,
    val reason: String,
)

/** 一轮批注定位快照；pageHeight 为页面总高（纯数值）。 */
data class MarkState(
    val placements: List<MarkPlacement>,
    val pageHeight: Float,
    val nowMs: Long,
)

/** 事件封闭集合：批量定位批注线 / 复位，输入收口在 LinemarkHost。 */
sealed interface LinemarkEvent {
    /** 按正文偏移计算各批注线在版心的纵向位置与避让标记。 */
    data class Locate(
        val offsets: List<Float>,
        val marginTop: Float,
        val marginBottom: Float,
        val lineHeight: Float,
        val pageHeight: Float,
        val nowMs: Long,
    ) : LinemarkEvent

    /** 复位到空快照；累计统计不清零。 */
    data object Reset : LinemarkEvent
}

/** 处置标记：PLAIN 无需避让；AVOID 贴边避让；COLLIDE 相邻锚点碰撞；FAILED 脏数据。 */
enum class LinemarkMark { PLAIN, AVOID, COLLIDE, REJECTED, FAILED }

/** 宿主显式四态：Ready / Degraded（锚点碰撞）/ Empty（无锚点）/ Failed（偏移或版面参数非法）。 */
enum class LinemarkStage { Ready, Degraded, Empty, Failed }
