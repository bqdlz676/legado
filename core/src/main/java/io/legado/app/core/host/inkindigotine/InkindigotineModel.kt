package io.legado.app.core.host.inkindigotine

/**
 * 靛蓝（indigotine）纯数据模型（为什么这样做：把靛蓝素含量与还原浴酸碱度折算成蓝深沉度
 * 与是否泛灰的不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import）。
 */

/**
 * 靛蓝规格（不可变，外部只读）。
 *
 * @property pigmentRatio 靛蓝素含量占比，钳到 [0, 1]（判据①）。
 * @property vatAlkalinity 还原浴酸碱度，钳到 [0, 1]（判据②）。
 */
data class IndigotineSpec(
    val pigmentRatio: Float,
    val vatAlkalinity: Float,
)

/**
 * 靛蓝状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设色素时含量恒 0、酸碱度恒 0（判据⑥ Empty 口径）。
 * @property depth 蓝深沉度归一值，按判据③折算并钳到 [0, 1]。
 * @property greyed 酸碱度严格小于 0.25 时判为泛灰（判据④）。
 */
data class IndigotineState(
    val spec: IndigotineSpec,
    val depth: Float,
    val greyed: Boolean,
)

/** 事件封闭集合：靛蓝发动作，色素 / 酸碱度规则收口在 [InkindigotineHost]。 */
sealed interface InkindigotineEvent {

    /** 设靛蓝素含量占比；越界钳到 [0, 1]，连续同色素同酸碱度幂等（判据①⑤）。 */
    data class SetPigment(val v: Float) : InkindigotineEvent

    /** 设还原浴酸碱度；越界钳到 [0, 1]，连续同酸碱度同色素幂等（判据②⑤）。 */
    data class SetVat(val v: Float) : InkindigotineEvent

    /** 复位到未设色素态；累计统计不清零。 */
    data object Reset : InkindigotineEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 泛灰 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkindigotineMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 色素或酸碱度越界被钳回区间。 */
    CLAMPED,

    /** 酸碱度 < 0.25，判为泛灰。 */
    GREYED,

    /** 连续同色素同酸碱度，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / greyed）/ Empty（未设色素）/ Failed。 */
enum class InkindigotineStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
