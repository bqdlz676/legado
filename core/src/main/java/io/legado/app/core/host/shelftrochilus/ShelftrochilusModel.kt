package io.legado.app.core.host.shelftrochilus

/**
 * 涡卷（trochilus）纯数据模型（为什么这样做：把涡卷圈数与内旋半径折算成收卷紧密度
 * 与是否散卷的不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import）。
 */

/**
 * 涡卷规格（不可变，外部只读）。
 *
 * @property coilTurns 涡卷圈数，钳到 [1, 7]（判据①）。
 * @property innerRadiusMm 内旋半径，毫米，钳到 [2, 40]（判据②）。
 */
data class TrochilusSpec(
    val coilTurns: Int,
    val innerRadiusMm: Float,
)

/**
 * 涡卷状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设圈数时圈数恒 1、内旋半径恒 2（判据⑥ Empty 口径）。
 * @property tightness 收卷紧密度归一值，按判据③折算并钳到 [0, 1]。
 * @property uncoiled 内旋半径严格大于 30mm 时判为散卷（判据④）。
 */
data class TrochilusState(
    val spec: TrochilusSpec,
    val tightness: Float,
    val uncoiled: Boolean,
)

/** 事件封闭集合：涡卷发动作，圈数 / 半径规则收口在 [ShelftrochilusHost]。 */
sealed interface ShelftrochilusEvent {

    /** 设涡卷圈数；越界钳到 [1, 7]，连续同圈数同半径幂等（判据①⑤）。 */
    data class SetTurns(val n: Int) : ShelftrochilusEvent

    /** 设内旋半径（毫米）；越界钳到 [2, 40]，连续同半径同圈数幂等（判据②⑤）。 */
    data class SetRadius(val v: Float) : ShelftrochilusEvent

    /** 复位到未设圈数态；累计统计不清零。 */
    data object Reset : ShelftrochilusEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 散卷 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelftrochilusMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 圈数或半径越界被钳回区间。 */
    CLAMPED,

    /** 内旋半径 > 30mm，判为散卷。 */
    UNCOILED,

    /** 连续同圈数同半径，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / uncoiled）/ Empty（未设圈数）/ Failed。 */
enum class ShelftrochilusStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
