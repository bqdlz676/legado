package io.legado.app.core.host.pageturn

/** 翻页进度输出快照：全书百分比整数、剩余页数、章内百分比整数。 */
data class TurnState(
    val configured: Boolean,
    val progressPercent: Int,
    val remainingPages: Int,
    val chapterPercent: Int,
    val clamped: Boolean,
)

/** 翻页进度事件封闭集合：钳位与百分比换算收口在 [PageturnHost]。 */
sealed interface TurnEvent {

    /** 按当前页/总页/章内偏移/章内总页换算进度；nowMs 口径入参。 */
    data class Progress(
        val current: Int,
        val total: Int,
        val chapterOffset: Int,
        val chapterTotal: Int,
        val nowMs: Long,
    ) : TurnEvent

    /** 换算途中报错；已有进度保留不回滚。 */
    data class Fail(val reason: String) : TurnEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : TurnEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class TurnMark {
    PLAIN,
    CLAMPED,
    REJECTED,
    INVALID,
    EMPTY,
    FAILED,
    DEGRADED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class TurnStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
