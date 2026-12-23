package io.legado.app.core.host.typeblank2

/** 空态场景封闭集合：字号越界 / 行距非法 / 视口过小 / 非空态。 */
enum class Typeblank2Scene {
    /** 非空态：排版参数可正常收口。 */
    NONE,

    /** 基准字号低于 9 或高于 64。 */
    FONT_OUT_OF_RANGE,

    /** 行距倍率低于 800 或高于 2000。 */
    LINE_RATIO_INVALID,

    /** 视口高度低于 24，放不下基本版面。 */
    VIEWPORT_TOO_SMALL,
}

/** 一条空态建议：文案键、建议动作、所属场景、严重级、是否可重试。 */
data class Typeblank2Advice(
    val copyKey: String,
    val suggestion: String,
    val scene: Typeblank2Scene,
    val severity: Int,
    val retryable: Boolean,
)

/** 一次评估结论：场景、建议、三项排版参数与评估时间。 */
data class Typeblank2Result(
    val scene: Typeblank2Scene,
    val advice: Typeblank2Advice,
    val fontPx: Int,
    val ratioPerMille: Int,
    val viewportHeightPx: Int,
    val atMs: Long,
)

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class Typeblank2HostState {
    /** 参数全部合法，可正常上屏。 */
    Ready,

    /** 参数合法但视口偏窄，建议提示回调。 */
    Degraded,

    /** 命中某类空态，等待用户补参数。 */
    Empty,

    /** 入参为负等非法取值。 */
    Failed,
}

/** 事件封闭集合：调度侧只翻译事件，空态判定收口在 Host。 */
sealed interface Typeblank2Event {

    /** 发起一次评估：字号、行距倍率、视口高；nowMs 由外部携带。 */
    data class Assess(
        val fontPx: Int,
        val ratioPerMille: Int,
        val viewportHeightPx: Int,
        val nowMs: Long,
    ) : Typeblank2Event

    /** 复位到初始快照；累计统计不清零。 */
    data object Reset : Typeblank2Event
}

/**
 * 不可变状态快照（外部只读）。
 *
 * 尚未评估时 latest 取一条全零占位结论，不做 null 兜底。
 */
data class Typeblank2State(
    val latest: Typeblank2Result,
    val history: List<Typeblank2Result>,
)
