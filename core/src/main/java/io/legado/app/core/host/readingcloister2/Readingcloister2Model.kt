package io.legado.app.core.host.readingcloister2

/**
 * 阅读双廊纯数据模型（为什么这样做：把双廊间距与连桥数折算成连通度与是否绕远的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 双廊规格（不可变，外部只读）。
 *
 * @property corridorGapDp 双廊间距（dp），钳到 [400, 2000]（判据①）。
 * @property bridgeCount 连桥数，钳到 [0, 6]（判据②）。
 */
data class Cloister2Spec(
    val corridorGapDp: Float,
    val bridgeCount: Int,
)

/**
 * 双廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前双廊规格；未设廊距时间距恒 0、连桥数恒 0（判据⑥ Empty 口径）。
 * @property connectivity 连通度，按判据③折算并钳到 [0, 1]。
 * @property detour 连通度 < 0.25 判为绕远（判据④）。
 */
data class Cloister2State(
    val spec: Cloister2Spec,
    val connectivity: Float,
    val detour: Boolean,
)

/** 事件封闭集合：阅读双廊发动作，廊距 / 连桥数规则收口在 [Readingcloister2Host]。 */
sealed interface Readingcloister2Event {

    /** 设双廊间距（dp）；越界钳到 [400, 2000]，连续同廊距同桥数幂等（判据①⑤）。 */
    data class SetGap(val g: Float) : Readingcloister2Event

    /** 设连桥数；越界钳到 [0, 6]，连续同桥数同廊距幂等（判据②⑤）。 */
    data class SetBridges(val n: Int) : Readingcloister2Event

    /** 复位到未设廊距态；累计统计不清零。 */
    data object Reset : Readingcloister2Event
}

/** 本包内收口标记：常规接受 / 越界钳制 / 绕远 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class Readingcloister2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 廊距或连桥数越界被钳回区间。 */
    CLAMPED,

    /** 连通度 < 0.25，判为绕远。 */
    DETOUR,

    /** 连续同廊距同桥数，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / detour）/ Empty（未设廊距）/ Failed。 */
enum class Readingcloister2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
