package io.legado.app.core.host.inkrouge

/**
 * 胭脂墨纯数据模型（为什么这样做：把朱砂比例与胶浓度折算成显色艳度与是否淤滞的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 胭脂墨规格（不可变，外部只读）。
 *
 * @property cinnabarRatio 朱砂比例，钳到 [0, 1]（判据①）。
 * @property glueConcentration 胶浓度，钳到 [0, 1]（判据②）。
 */
data class RougeSpec(
    val cinnabarRatio: Float,
    val glueConcentration: Float,
)

/**
 * 胭脂墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前胭脂墨规格；未设朱砂时朱砂比例恒 0、胶浓度恒 0（判据⑥ Empty 口径）。
 * @property vividness 显色艳度，钳到 [0, 1]（判据③）。
 * @property sluggish 胶浓度 > 0.8 判为淤滞（判据④）。
 */
data class RougeState(
    val spec: RougeSpec,
    val vividness: Float,
    val sluggish: Boolean,
)

/** 事件封闭集合：胭脂墨发动作，朱砂 / 胶规则收口在 [InkrougeHost]。 */
sealed interface InkrougeEvent {

    /** 设朱砂比例；越界钳到 [0, 1]，连续同比同胶幂等（判据①⑤）。 */
    data class SetCinnabar(val r: Float) : InkrougeEvent

    /** 设胶浓度；越界钳到 [0, 1]，连续同胶同比幂等（判据②⑤）。 */
    data class SetGlue(val c: Float) : InkrougeEvent

    /** 复位到未设朱砂态；累计统计不清零。 */
    data object Reset : InkrougeEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 淤滞 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkrougeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 朱砂比例或胶浓度越界被钳回区间。 */
    CLAMPED,

    /** 胶浓度 > 0.8，判为淤滞。 */
    SLUGGISH,

    /** 连续同比同胶，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / sluggish）/ Empty（未设朱砂）/ Failed。 */
enum class InkrougeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
