package io.legado.app.core.host.shelfbalteus

/**
 * 腰线束腰纯数据模型（为什么这样做：把腰高与分段接缝数折算成横向束腰度与是否错台的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 腰线规格（不可变，外部只读）。
 *
 * @property waistHeightMm 腰高（毫米），钳到 [8, 160]（判据①）。
 * @property jointCount 分段接缝数，钳到 [1, 20]（判据②）。
 */
data class BalteusSpec(
    val waistHeightMm: Float,
    val jointCount: Int,
)

/**
 * 腰线状态快照（不可变，外部只读）。
 *
 * @property spec 当前腰线规格；未设腰高时腰高恒下限、接缝数恒下限（判据⑥ Empty 口径）。
 * @property cinch 横向束腰度，钳到 [0, 1]（判据③）。
 * @property stepped 接缝数为 3 的倍数判为错台（判据④）。
 */
data class BalteusState(
    val spec: BalteusSpec,
    val cinch: Float,
    val stepped: Boolean,
)

/** 事件封闭集合：腰线发动作，腰高 / 接缝数规则收口在 [ShelfbalteusHost]。 */
sealed interface ShelfbalteusEvent {

    /** 设腰高；越界钳到 [8, 160]，连续同腰高同接缝幂等（判据①⑤）。 */
    data class SetWaist(val v: Float) : ShelfbalteusEvent

    /** 设分段接缝数；越界钳到 [1, 20]，连续同接缝同腰高幂等（判据②⑤）。 */
    data class SetJoints(val n: Int) : ShelfbalteusEvent

    /** 复位到未设腰高态；累计统计不清零。 */
    data object Reset : ShelfbalteusEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 错台 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfbalteusMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 腰高或接缝数越界被钳回区间。 */
    CLAMPED,

    /** 接缝数为 3 的倍数，判为错台。 */
    STEPPED,

    /** 连续同腰高同接缝，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / stepped）/ Empty（未设腰高）/ Failed。 */
enum class ShelfbalteusStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
