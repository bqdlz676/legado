package io.legado.app.core.host.pageruler

/** 行标尺输入规格：字高 / 行距 / 段间距 / 页边距 / 视口高，单位均为整数像素。 */
data class RulerSpec(
    val charHeight: Int,
    val lineGap: Int,
    val paraGap: Int,
    val topPadding: Int,
    val bottomPadding: Int,
    val viewportHeight: Int,
)

/** 行标尺输出快照：每行基线 y 坐标、每屏可容行数与底部剩余像素。 */
data class RulerState(
    val configured: Boolean,
    val baselines: List<Int>,
    val linesPerScreen: Int,
    val leftoverPx: Int,
    val stepPx: Int,
)

/** 行标尺事件封闭集合：测量规则收口在 [PagerulerHost]。 */
sealed interface RulerEvent {

    /** 按给定规格重算基线与可容行数；nowMs 口径入参，宿主不读系统钟。 */
    data class Measure(
        val spec: RulerSpec,
        val nowMs: Long,
    ) : RulerEvent

    /** 测量途中报错；已有基线保留不回滚。 */
    data class Fail(val reason: String) : RulerEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : RulerEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class RulerMark {
    PLAIN,
    CLAMPED,
    REJECTED,
    INVALID,
    EMPTY,
    FAILED,
    DEGRADED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class RulerStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
