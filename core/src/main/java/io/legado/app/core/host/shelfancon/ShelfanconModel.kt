package io.legado.app.core.host.shelfancon

/**
 * 卷轴托（ancon）纯数据模型（为什么这样做：把托臂长与涡卷圈数的归一结果收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 托臂规格（不可变，外部只读）。
 *
 * @property armLengthMm 托臂长（毫米），钳到 [10, 400]（判据①）。
 * @property voluteTurns 涡卷圈数，钳到 [0, 6]（判据②）。
 */
data class AnconSpec(
    val armLengthMm: Int,
    val voluteTurns: Int,
)

/**
 * 托臂状态快照（不可变，外部只读）。
 *
 * @property spec 当前托臂规格；无托况时托臂长恒 10、圈数恒 0（判据⑥ Empty 口径）。
 * @property cantilever 悬挑承载折算值，钳到 [0, 1]，1 为满载（判据③）。
 * @property leaning 是否外倾；托臂长 > 320 时为 true（判据④）。
 */
data class AnconState(
    val spec: AnconSpec,
    val cantilever: Float,
    val leaning: Boolean,
)

/** 事件封闭集合：封面侧发动作，托臂规则收口在 [ShelfanconHost]。 */
sealed interface ShelfanconEvent {

    /** 设托臂长（毫米）；越界钳到 [10, 400]，连续相同臂长 + 圈数幂等（判据①⑤）。 */
    data class SetArm(val mm: Int) : ShelfanconEvent

    /** 设涡卷圈数；越界钳到 [0, 6]，连续相同臂长 + 圈数幂等（判据②⑤）。 */
    data class SetTurns(val turns: Int) : ShelfanconEvent

    /** 复位到无托况态；累计统计不清零。 */
    data object Reset : ShelfanconEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 外倾置位 / 同参幂等 / 空态拒入 / 非法输入进 Failed。 */
enum class ShelfanconMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 托臂长或圈数越界被钳回。 */
    CLAMPED,

    /** 托臂长超过外倾阈值，悬挑外倾。 */
    LEANING,

    /** 连续相同臂长 + 圈数，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入进 Failed（保留口径，Int 输入无可表示的非有限值）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / leaning）/ Empty（未设托臂）/ Failed。 */
enum class ShelfanconStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
