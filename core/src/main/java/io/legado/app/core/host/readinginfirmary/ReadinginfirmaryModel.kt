package io.legado.app.core.host.readinginfirmary

/**
 * 阅览室医务所（infirmary）纯数据模型（为什么这样做：把休养比例与投诉上限折算成劳损度
 * 与投诉计数的不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import）。
 *
 * 判据对照（规则收口在 [ReadinginfirmaryHost]）：
 * - ① restRatio ∈ [0, 1]，越界钳回并计 clamped。
 * - ② complaintCap ∈ [1, 16]，构造入参越界钳回。
 * - ③ strain = max(0, strain + 0.25 − restRatio×0.5)，取 0 下界。
 * - ④ complaints > complaintCap（严格大于）判 Strained。
 * - ⑤ 同 r 连入幂等，strain 不变；complaints 只在 Complain 时 +1。
 * - ⑥ 四态 Fresh / Strained / Treated / Closed 穷尽。
 */

/**
 * 医务所规格（不可变，外部只读）。
 *
 * @property restRatio 休养比例，归一到 [0, 1]（判据①）。
 * @property complaintCap 投诉上限，钳到 [1, 16]（判据②）。
 */
data class InfirmarySpec(
    val restRatio: Float,
    val complaintCap: Int,
)

/**
 * 医务所状态快照（不可变，外部只读）。
 *
 * @property spec 当前医务所规格；未发事件时两维取构造入参钳制后的值（判据⑥ Fresh 口径）。
 * @property strain 劳损度，钳到 [0, 1] 下界 0（判据③）。
 * @property complaints 累计投诉数，仅 Complain 事件自增（判据⑤）。
 */
data class InfirmaryState(
    val spec: InfirmarySpec,
    val strain: Float,
    val complaints: Int,
)

/** 事件封闭集合：医务所侧发动作，比例钳制与劳损 / 投诉判定收口在 [ReadinginfirmaryHost]。 */
sealed interface InfirmaryEvent {

    /** 休养；r 钳到 [0, 1]，同 r 同 stage 幂等（判据①⑤）。 */
    data class Rest(val r: Float) : InfirmaryEvent

    /** 投诉；complaints +1，超上限判 Strained（判据④⑤）。 */
    data object Complain : InfirmaryEvent

    /** 诊疗康复；劳损清零，落 Treated（判据⑥）。 */
    data object markHealthy : InfirmaryEvent

    /** 复位到 Closed；累计统计不清零。 */
    data object Reset : InfirmaryEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 劳损超限 / 同参幂等 / 拒入 / 非有限输入 / 已康复。 */
enum class InfirmaryMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 休养比例越界被钳回。 */
    CLAMPED,

    /** 投诉数严格大于上限，判 Strained。 */
    STRAINED,

    /** 连续同 r 同 stage，strain 未改。 */
    IDEMPOTENT,

    /** 拒入路径上被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入未进入判定。 */
    INVALID,

    /** markHealthy 诊疗康复落定。 */
    TREATED,
}

/** 宿主四态：Fresh（初始 / 未超限）/ Strained（投诉超限）/ Treated（诊疗后）/ Closed（复位后）。 */
enum class InfirmaryStage {
    Fresh,
    Strained,
    Treated,
    Closed,
}
