package io.legado.app.core.host.typeline2

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class Typeline2HostState {
    /** 字号、行距倍率与视口高度均在舒适区间，分页结果可直接上屏。 */
    Ready,

    /** 行距贴边或整页仅能容纳一行，可用但建议提示回调。 */
    Degraded,

    /** 尚未发起过分行评估。 */
    Empty,

    /** 字号非正、倍率非法、视口非正或连一行都容纳不下。 */
    Failed,
}

/** 一次分行结论：字号、倍率、视口高、行高、段间距与每页行数。 */
data class Typeline2Result(
    val fontPx: Int,
    val ratioPerMille: Int,
    val viewportHeightPx: Int,
    val lineHeightPx: Int,
    val paragraphGapPx: Int,
    val linesPerPage: Int,
    val atMs: Long,
)

/** 事件封闭集合：调度侧只翻译事件，分行判定收口在 Host。 */
sealed interface Typeline2Event {

    /** 发起一次分行：字号（px）、行距倍率（千分比）、视口高（px）；nowMs 外部携带。 */
    data class Evaluate(
        val fontPx: Int,
        val ratioPerMille: Int,
        val viewportHeightPx: Int,
        val nowMs: Long,
    ) : Typeline2Event

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : Typeline2Event
}

/**
 * 不可变状态快照（外部只读）。
 *
 * 尚未评估时 latest 取一条全零占位结论，不做 null 兜底。
 */
data class Typeline2State(
    val latest: Typeline2Result,
    val history: List<Typeline2Result>,
)
