package io.legado.app.core.host.shelfpulvinus

/**
 * 垫石纯数据模型（为什么这样做：把垫石高度与承压面折算成缓冲减震度与是否压裂的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 垫石规格（不可变，外部只读）。
 *
 * @property padHeightMm 垫石高度（毫米），钳到 [5, 120]（判据①）。
 * @property bearingAreaCm2 承压面（平方厘米），钳到 [20, 900]（判据②）。
 */
data class PulvinusSpec(
    val padHeightMm: Float,
    val bearingAreaCm2: Float,
)

/**
 * 垫石状态快照（不可变，外部只读）。
 *
 * @property spec 当前垫石规格；未设垫高时高度恒 0、承压面 0（判据⑥ Empty 口径）。
 * @property cushioning 缓冲减震度，按判据③折算并钳到 [0, 1]。
 * @property cracked 承压面 < 60 判为压裂（判据④）。
 */
data class PulvinusState(
    val spec: PulvinusSpec,
    val cushioning: Float,
    val cracked: Boolean,
)

/** 事件封闭集合：垫石发动作，垫高 / 承压面规则收口在 [ShelfpulvinusHost]。 */
sealed interface ShelfpulvinusEvent {

    /** 设垫石高度；越界钳到 [5, 120]，同垫高同承压面幂等（判据①⑤）。 */
    data class SetHeight(val v: Float) : ShelfpulvinusEvent

    /** 设承压面；越界钳到 [20, 900]，同承压面同垫高幂等（判据②⑤）。 */
    data class SetArea(val v: Float) : ShelfpulvinusEvent

    /** 复位到未设垫高态；累计统计不清零。 */
    data object Reset : ShelfpulvinusEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 压裂 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfpulvinusMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 垫高或承压面越界被钳回。 */
    CLAMPED,

    /** 承压面低于压裂阈值，判压裂。 */
    CRACKED,

    /** 同垫高同承压面，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / cracked）/ Empty（未设垫高）/ Failed。 */
enum class ShelfpulvinusStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
