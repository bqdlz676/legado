package io.legado.app.core.host.readingvestibule

/**
 * 阅读门厅纯数据模型（为什么这样做：把门厅进深与换气次数折算成过渡舒适与是否闷滞的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 门厅规格（不可变，外部只读）。
 *
 * @property depthDp 门厅进深（dp），钳到 [300, 1500]（判据①）。
 * @property airChangePerHour 每小时换气次数，钳到 [0, 12]（判据②）。
 */
data class VestibuleSpec(
    val depthDp: Float,
    val airChangePerHour: Float,
)

/**
 * 门厅状态快照（不可变，外部只读）。
 *
 * @property spec 当前门厅规格；未设进深时进深 300、换气 0（判据⑥ Empty 口径）。
 * @property transition 过渡舒适，钳到 [0, 1]（判据③）。
 * @property stagnant 换气次数低于 2 判为闷滞（判据④）。
 */
data class VestibuleState(
    val spec: VestibuleSpec,
    val transition: Float,
    val stagnant: Boolean,
)

/** 事件封闭集合：门厅侧发动作，过渡规则收口在 [ReadingvestibuleHost]。 */
sealed interface ReadingvestibuleEvent {

    /** 上报门厅进深；越界钳到 [300, 1500]，连续同进深同换气幂等（判据①⑤）。 */
    data class SetDepth(val d: Float) : ReadingvestibuleEvent

    /** 上报换气次数；越界钳到 [0, 12]，连续同换气同进深幂等（判据②⑤）。 */
    data class SetAirChange(val a: Float) : ReadingvestibuleEvent

    /** 复位到未设进深态；累计统计不清零。 */
    data object Reset : ReadingvestibuleEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 闷滞 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingvestibuleMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 进深或换气次数越界被钳回。 */
    CLAMPED,

    /** 换气不足，闷滞置位。 */
    STAGNANT,

    /** 连续同进深同换气，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / stagnant）/ Empty（未设进深）/ Failed。 */
enum class ReadingvestibuleStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
