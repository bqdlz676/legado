package io.legado.app.core.host.readingledge

/**
 * 阅读窗台纯数据模型（为什么这样做：把台深与书高归一后的滑落风险、挡条判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 搁书位规格（不可变，外部只读）。
 *
 * @property depthMm 窗台台深 mm，钳到 [80, 400]（判据①）。
 * @property bookHeightMm 书本高度 mm，钳到 [100, 350]（判据②）。
 */
data class LedgeSpec(
    val depthMm: Float,
    val bookHeightMm: Float,
)

/**
 * 搁书位状态快照（不可变，外部只读）。
 *
 * @property spec 当前搁书位规格；无台深信息时台深取下限、书高取下限（判据⑥ Empty）。
 * @property slipRisk 滑落风险归一值，钳到 [0, 1]（判据③）。
 * @property needsRail 是否需挡条；风险 > 0.75 为 true（判据④）。
 */
data class LedgeState(
    val spec: LedgeSpec,
    val slipRisk: Float,
    val needsRail: Boolean,
)

/** 事件封闭集合：排版侧发动作，窗台规则收口在 [ReadingledgeHost]。 */
sealed interface ReadingledgeEvent {

    /** 设台深；越界钳到 [80, 400]，同深同高幂等（判据①⑤）。 */
    data class SetDepth(val mm: Float) : ReadingledgeEvent

    /** 设书高；越界钳到 [100, 350]，同深同高幂等（判据②⑤）。 */
    data class SetHeight(val mm: Float) : ReadingledgeEvent

    /** 复位到无台深态；累计统计不清零。 */
    data object Reset : ReadingledgeEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 需挡条 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class ReadingledgeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 台深或书高越界被钳回。 */
    CLAMPED,

    /** 风险超阈值，需加装挡条。 */
    NEEDS_RAIL,

    /** 连续同深同高，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / needsRail）/ Empty（未设台深）/ Failed。 */
enum class ReadingledgeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
