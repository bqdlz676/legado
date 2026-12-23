package io.legado.app.core.host.inkslab

/**
 * 墨石台纯数据模型（为什么这样做：把用水量与研磨圈数归一后的墨浓度、续水判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 砚台规格（不可变，外部只读）。
 *
 * @property waterMl 用水量 ml，钳到 [0, 30]（判据①）。
 * @property grindTurns 研磨圈数，钳到 [0, 600]（判据②）。
 */
data class SlabSpec(
    val waterMl: Float,
    val grindTurns: Int,
)

/**
 * 砚台状态快照（不可变，外部只读）。
 *
 * @property spec 当前砚台规格；无水量信息时水量 0、圈数 0（判据⑥ Empty）。
 * @property density 墨浓度归一值，钳到 [0, 1]（判据③）。
 * @property needWater 是否需续水；水少且研磨多时为 true（判据④）。
 */
data class SlabState(
    val spec: SlabSpec,
    val density: Float,
    val needWater: Boolean,
)

/** 事件封闭集合：研墨侧发动作，砚台规则收口在 [InkslabHost]。 */
sealed interface InkslabEvent {

    /** 设用水量；越界钳到 [0, 30]，连续同水同圈数幂等（判据①⑤）。 */
    data class SetWater(val ml: Float) : InkslabEvent

    /** 设研磨圈数；越界钳到 [0, 600]，连续同水同圈数幂等（判据②⑤）。 */
    data class SetTurns(val n: Int) : InkslabEvent

    /** 复位到无水量态；累计统计不清零。 */
    data object Reset : InkslabEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 需续水 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class InkslabMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 水量或圈数越界被钳回。 */
    CLAMPED,

    /** 水少研磨多，需续水。 */
    NEED_WATER,

    /** 连续同水同圈数，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / needWater）/ Empty（未设水量）/ Failed。 */
enum class InkslabStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
