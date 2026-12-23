package io.legado.app.core.host.inksmalt2

/**
 * 花青墨纯数据模型（为什么这样做：把钴料配比与草木灰配比折算成色纯度与是否夹灰粒的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 花青墨规格（不可变，外部只读）。
 *
 * @property cobaltRatio 钴料配比归一值，钳到 [0, 1]（判据①）。
 * @property ashRatio 草木灰配比归一值，钳到 [0, 1]（判据②）。
 */
data class SmaltSpec(
    val cobaltRatio: Float,
    val ashRatio: Float,
)

/**
 * 花青墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；构造入参越界在 Host 入口钳回区间。
 * @property purity 成色纯度，按判据③折算并钳到 [0, 1]。
 * @property grainy 灰配比严格大于 0.5 时判为夹灰粒（判据④）。
 */
data class SmaltState(
    val spec: SmaltSpec,
    val purity: Float,
    val grainy: Boolean,
)

/** 事件封闭集合：花青墨发动作，钴 / 灰配比与碾磨规则收口在 [Inksmalt2Host]。 */
sealed interface Inksmalt2Event {

    /** 设钴料配比；越界钳到 [0, 1]，连续同参幂等（判据①⑤）。 */
    data class SetCobalt(val c: Float) : Inksmalt2Event

    /** 设草木灰配比；越界钳到 [0, 1]，连续同参幂等（判据②⑤）。 */
    data class SetAsh(val a: Float) : Inksmalt2Event

    /** 碾磨：成墨入 Pure（判据⑥）。 */
    data object Mill : Inksmalt2Event

    /** 复位到构造初始规格；累计统计不清零。 */
    data object Reset : Inksmalt2Event
}

/** 本包内收口标记：常规接受 / 越界钳制 / 碾磨成墨 / 同参幂等 / 空态拒入 / 非有限输入进 INVALID。 */
enum class SmaltMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 钴料或灰配比越界被钳回区间。 */
    CLAMPED,

    /** 碾磨完成，入 Pure。 */
    PURE,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 空态 / 非法下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Coarse（粗料未调）/ Milled（已调参未碾磨）/ Pure（碾磨成墨）/ Reset（已复位）。 */
enum class SmaltStage {
    Coarse,
    Milled,
    Pure,
    Reset,
}
