package io.legado.app.core.host.readingambulacrum

/**
 * 廊段（ambulacrum）纯数据模型（为什么这样做：把廊段数与转角节点折算成回廊通行流畅度
 * 与是否淤塞的不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import，也不读系统时钟）。
 */

/**
 * 廊段规格（不可变，外部只读）。
 *
 * @property bays 廊段数，钳到 [1, 80]（判据①）。
 * @property turnNodes 转角节点数，钳到 [0, 16]（判据②）。
 */
data class AmbulacrumSpec(
    val bays: Int,
    val turnNodes: Int,
)

/**
 * 廊段状态快照（不可变，外部只读）。
 *
 * @property spec 当前廊段规格；未设廊段时廊段数恒 1、转角数恒 0（判据⑥ Empty 口径）。
 * @property flow 回廊通行流畅度归一值，钳到 [0, 1]（判据③）。
 * @property congested 转角节点多于 12 时判淤塞（判据④）。
 */
data class AmbulacrumState(
    val spec: AmbulacrumSpec,
    val flow: Float,
    val congested: Boolean,
)

/** 事件封闭集合：廊段发起动作，折算规则收口在 [ReadingambulacrumHost]。 */
sealed interface ReadingambulacrumEvent {

    /** 设廊段数；越界钳到 [1, 80]，连续同廊段同转角幂等（判据①⑤）。 */
    data class SetBays(val n: Int) : ReadingambulacrumEvent

    /** 设转角节点数；越界钳到 [0, 16]，连续同转角同廊段幂等（判据②⑤）。 */
    data class SetTurns(val n: Int) : ReadingambulacrumEvent

    /** 复位到未设廊段态；累计统计不清零。 */
    data object Reset : ReadingambulacrumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 淤塞 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingambulacrumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 廊段数或转角节点数越界被钳回。 */
    CLAMPED,

    /** 转角节点数超淤塞闸门，廊段判淤塞。 */
    CONGESTED,

    /** 连续同廊段同转角，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / congested）/ Empty（未设廊段）/ Failed。 */
enum class ReadingambulacrumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
