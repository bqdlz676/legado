package io.legado.app.core.host.inkvandyke

/**
 * 凡戴克棕墨纯数据模型（为什么这样做：把泥炭浸提时长与铁盐比例折算成深棕沉着度与是否泛绿的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有研钵 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 凡戴克棕墨规格（不可变，外部只读）。
 *
 * @property peatHours 泥炭浸提时长（小时），钳到 [0, 72]（判据①）。
 * @property ironSaltRatio 铁盐比例，钳到 [0, 0.5]（判据②）。
 */
data class VandykeSpec(
    val peatHours: Int,
    val ironSaltRatio: Float,
)

/**
 * 凡戴克棕墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前棕墨规格；未设浸提时长时时长恒 0、铁盐恒 0（判据⑥ Empty 口径）。
 * @property depth 深棕沉着度归一值，按判据③折算并钳到 [0, 1]。
 * @property greened 铁盐比例严格大于 0.3 时判为泛绿（判据④）。
 */
data class VandykeState(
    val spec: VandykeSpec,
    val depth: Float,
    val greened: Boolean,
)

/** 事件封闭集合：棕墨发动作，浸提时长 / 铁盐比例规则收口在 [InkvandykeHost]。 */
sealed interface InkvandykeEvent {

    /** 设泥炭浸提时长（小时）；越界钳到 [0, 72]，连续同时同铁盐幂等（判据①⑤）。 */
    data class SetPeat(val h: Int) : InkvandykeEvent

    /** 设铁盐比例；越界钳到 [0, 0.5]，连续同铁盐同时长幂等（判据②⑤）。 */
    data class SetIronSalt(val v: Float) : InkvandykeEvent

    /** 复位到未设浸提态；累计统计不清零。 */
    data object Reset : InkvandykeEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 泛绿 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkvandykeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 浸提时长或铁盐比例越界被钳回区间。 */
    CLAMPED,

    /** 铁盐比例 > 0.3，判为泛绿。 */
    GREENED,

    /** 连续同时同铁盐，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / greened）/ Empty（未设浸提）/ Failed。 */
enum class InkvandykeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
