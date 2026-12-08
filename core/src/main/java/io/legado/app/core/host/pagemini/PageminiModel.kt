package io.legado.app.core.host.pagemini

/** 进度条量程：游标刻度折算到 0–1000，超出按此值夹紧。 */
const val PROGRESS_MAX = 1000

/** 迷你进度条快照：游标 0–1000 位置与各章边界在条上的刻度位置列表。 */
data class MiniState(
    val configured: Boolean,
    val thumbPos: Int,
    val chapterMarks: List<Int>,
    val chapterCount: Int,
)

/** 迷你进度条事件封闭集合：位置映射与刻度换算收口在 [PageminiHost]。 */
sealed interface MiniEvent {

    /** 把当前页/总页/各章页数映射到条上位置；nowMs 口径入参。 */
    data class Map(
        val current: Int,
        val total: Int,
        val chapterPages: List<Int>,
        val nowMs: Long,
    ) : MiniEvent

    /** 映射途中报错；已有刻度保留不回滚。 */
    data class Fail(val reason: String) : MiniEvent

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : MiniEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class MiniMark {
    PLAIN,
    CLAMPED,
    REJECTED,
    INVALID,
    EMPTY,
    FAILED,
    DEGRADED,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class MiniStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
