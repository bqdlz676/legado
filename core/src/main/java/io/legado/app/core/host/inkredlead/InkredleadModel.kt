package io.legado.app.core.host.inkredlead

/**
 * 铅丹（red lead）纯数据模型（为什么这样做：把丹粉细度与油性媒材比例的归一结果收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 丹料规格（不可变，外部只读）。
 *
 * @property fineness 丹粉细度，钳到 [0, 1]，越细越接近 1（判据①）。
 * @property oilRatio 油性媒材比例，钳到 [0, 1]（判据②）。
 */
data class RedleadSpec(
    val fineness: Float,
    val oilRatio: Float,
)

/**
 * 丹料状态快照（不可变，外部只读）。
 *
 * @property spec 当前丹料规格；无丹况时细度恒 0、油比恒 0（判据⑥ Empty 口径）。
 * @property opacity 朱红覆盖力折算值，钳到 [0, 1]，1 为全覆盖（判据③）。
 * @property effloresced 是否返碱；油比 > 0.7 时为 true（判据④）。
 */
data class RedleadState(
    val spec: RedleadSpec,
    val opacity: Float,
    val effloresced: Boolean,
)

/** 事件封闭集合：封面侧发动作，丹料规则收口在 [InkredleadHost]。 */
sealed interface InkredleadEvent {

    /** 设丹粉细度；越界钳到 [0, 1]，连续相同细度 + 油比幂等（判据①⑤）。 */
    data class SetFine(val v: Float) : InkredleadEvent

    /** 设油性媒材比例；越界钳到 [0, 1]，连续相同细度 + 油比幂等（判据②⑤）。 */
    data class SetOil(val v: Float) : InkredleadEvent

    /** 复位到无丹况态；累计统计不清零。 */
    data object Reset : InkredleadEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 返碱置位 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkredleadMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 细度或油比越界被钳回。 */
    CLAMPED,

    /** 油比超过返碱阈值，朱红返碱。 */
    EFFLORESCED,

    /** 连续相同细度 + 油比，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / effloresced）/ Empty（未设细度）/ Failed。 */
enum class InkredleadStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
