package io.legado.app.core.host.shelfswing

/**
 * 书架翻板纯数据模型（为什么这样做：把翻面角与书重折算成翻转阻力与锁止标志的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 翻板规格（不可变，外部只读）。
 *
 * @property flipDeg 翻面角（度），钳到 [0, 90]（判据①）。
 * @property bookKg 书上重量（kg），钳到 [0, 20]（判据②）。
 */
data class SwingSpec(
    val flipDeg: Float,
    val bookKg: Float,
)

/**
 * 翻板状态快照（不可变，外部只读）。
 *
 * @property spec 当前翻板规格；未设翻角时翻面角 0、书重 0（判据⑥ Empty 口径）。
 * @property resistance 翻转阻力，钳到 [0, 1]（判据③）。
 * @property latch 阻力 > 0.7 判为需锁止（判据④）。
 */
data class SwingState(
    val spec: SwingSpec,
    val resistance: Float,
    val latch: Boolean,
)

/** 事件封闭集合：翻板侧发动作，阻力规则收口在 [ShelfswingHost]。 */
sealed interface ShelfswingEvent {

    /** 上报翻面角；越界钳到 [0, 90]，连续同翻角同书重幂等（判据①⑤）。 */
    data class SetFlip(val deg: Float) : ShelfswingEvent

    /** 上报书重；越界钳到 [0, 20]，连续同书重同翻角幂等（判据②⑤）。 */
    data class SetWeight(val kg: Float) : ShelfswingEvent

    /** 复位到未设翻角态；累计统计不清零。 */
    data object Reset : ShelfswingEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 需锁止 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfswingMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 翻面角或书重越界被钳回。 */
    CLAMPED,

    /** 阻力过大，需锁止置位。 */
    LATCH,

    /** 连续同翻角同书重，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / latch）/ Empty（未设翻角）/ Failed。 */
enum class ShelfswingStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
