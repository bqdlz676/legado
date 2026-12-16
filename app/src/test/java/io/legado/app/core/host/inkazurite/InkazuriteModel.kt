package io.legado.app.core.host.inkazurite

/**
 * 石青墨纯数据模型（为什么这样做：把石青粉重与漂洗次数折算成青碧纯度与是否返碱的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 石青墨规格（不可变，外部只读）。
 *
 * @property azuritePowderG 石青粉重（克），钳到 [0, 80]（判据①）。
 * @property washTimes 漂洗次数，钳到 [0, 9]（判据②）。
 */
data class AzuriteSpec(
    val azuritePowderG: Float,
    val washTimes: Int,
)

/**
 * 石青墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设粉重时粉重恒 0、漂洗次数恒 0（判据⑥ Empty 口径）。
 * @property blueness 青碧纯度归一值，按判据③折算并钳到 [0, 1]。
 * @property efflorescent 漂洗次数 ≤ 2 且粉重 > 40 时判为返碱（判据④）。
 */
data class AzuriteState(
    val spec: AzuriteSpec,
    val blueness: Float,
    val efflorescent: Boolean,
)

/** 事件封闭集合：石青墨发动作，粉重 / 漂洗次数规则收口在 [InkazuriteHost]。 */
sealed interface InkazuriteEvent {

    /** 设石青粉重（克）；越界钳到 [0, 80]，连续同粉重同漂洗幂等（判据①⑤）。 */
    data class SetPowder(val p: Float) : InkazuriteEvent

    /** 设漂洗次数；越界钳到 [0, 9]，连续同漂洗同粉重幂等（判据②⑤）。 */
    data class SetWash(val n: Int) : InkazuriteEvent

    /** 复位到未设粉重态；累计统计不清零。 */
    data object Reset : InkazuriteEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 返碱 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkazuriteMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 粉重或漂洗次数越界被钳回区间。 */
    CLAMPED,

    /** 漂洗 ≤ 2 且粉重 > 40，判为返碱。 */
    EFFLORESCENT,

    /** 连续同粉重同漂洗，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / efflorescent）/ Empty（未设粉重）/ Failed。 */
enum class InkazuriteStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
