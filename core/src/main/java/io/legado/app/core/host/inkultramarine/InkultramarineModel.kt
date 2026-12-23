package io.legado.app.core.host.inkultramarine

/**
 * 群青墨纯数据模型（为什么这样做：把青金石纯度与研磨时长折算成发色深度与是否返碱的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有砚台 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 群青墨规格（不可变，外部只读）。
 *
 * @property purity 青金石纯度，钳到 [0, 1]（判据①）。
 * @property grindHours 研磨时长（小时），钳到 [0, 24]（判据②）。
 */
data class UltramarineSpec(
    val purity: Float,
    val grindHours: Float,
)

/**
 * 群青墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设纯度时纯度恒 0、研磨时长恒 0（判据⑥ Empty 口径）。
 * @property depth 发色深度归一值，按判据③折算并钳到 [0, 1]。
 * @property effloresced 研磨时长严格大于 12 小时判为返碱（判据④）。
 */
data class UltramarineState(
    val spec: UltramarineSpec,
    val depth: Float,
    val effloresced: Boolean,
)

/** 事件封闭集合：制墨侧发动作，纯度 / 研磨时长规则收口在 [InkultramarineHost]。 */
sealed interface InkultramarineEvent {

    /** 设青金石纯度；越界钳到 [0, 1]，连续同纯同时长幂等（判据①⑤）。 */
    data class SetPurity(val v: Float) : InkultramarineEvent

    /** 设研磨时长（小时）；越界钳到 [0, 24]，连续同时长同纯幂等（判据②⑤）。 */
    data class SetHours(val v: Float) : InkultramarineEvent

    /** 复位到未设纯度态；累计统计不清零。 */
    data object Reset : InkultramarineEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 返碱 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkultramarineMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 纯度或研磨时长越界被钳回区间。 */
    CLAMPED,

    /** 研磨时长 > 12，判为返碱。 */
    EFFLORESCED,

    /** 连续同纯同时长，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / effloresced）/ Empty（未设纯度）/ Failed。 */
enum class InkultramarineStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
