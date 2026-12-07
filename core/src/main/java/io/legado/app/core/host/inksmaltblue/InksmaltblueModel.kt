package io.legado.app.core.host.inksmaltblue

/**
 * 钴玻璃蓝纯数据模型（为什么这样做：把玻璃粉粗细与油量折算成透明蓝深度与是否沉底的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 钴玻璃蓝规格（不可变，外部只读）。
 *
 * @property glassGrain 玻璃粉粗细，钳到 [0, 1]（判据①）。
 * @property oilLoad 油量，钳到 [0, 1]（判据②）。
 */
data class SmaltblueSpec(
    val glassGrain: Float,
    val oilLoad: Float,
)

/**
 * 钴玻璃蓝状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设玻璃粉时粉度恒 0、油量恒 0（判据⑥ Empty 口径）。
 * @property depth 透明蓝深度，按判据③折算并钳到 [0, 1]。
 * @property settling 油量 > 0.75 判为沉底（判据④）。
 */
data class SmaltblueState(
    val spec: SmaltblueSpec,
    val depth: Float,
    val settling: Boolean,
)

/** 事件封闭集合：钴玻璃蓝发动作，粉度 / 油量规则收口在 [InksmaltblueHost]。 */
sealed interface InksmaltblueEvent {

    /** 设玻璃粉粗细；越界钳到 [0, 1]，连续同参幂等（判据①⑤）。 */
    data class SetGrain(val v: Float) : InksmaltblueEvent

    /** 设油量；越界钳到 [0, 1]，连续同参幂等（判据②⑤）。 */
    data class SetOil(val v: Float) : InksmaltblueEvent

    /** 复位到未设玻璃粉态；累计统计不清零。 */
    data object Reset : InksmaltblueEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 沉底 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InksmaltblueMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 玻璃粉粗细或油量越界被钳回区间。 */
    CLAMPED,

    /** 油量 > 0.75，判为沉底。 */
    SETTLING,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / settling）/ Empty（未设玻璃粉）/ Failed。 */
enum class InksmaltblueStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
