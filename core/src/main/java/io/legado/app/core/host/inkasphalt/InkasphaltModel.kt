package io.legado.app.core.host.inkasphalt

/**
 * 地沥青纯数据模型（为什么这样做：把沥青纯度与研磨目数折算成墨色沉厚度与是否起霜的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 地沥青规格（不可变，外部只读）。
 *
 * @property purity 沥青纯度，钳到 [0, 1]（判据①）。
 * @property grindMesh 研磨目数，钳到 [80, 600]（判据②）。
 */
data class AsphaltSpec(
    val purity: Float,
    val grindMesh: Int,
)

/**
 * 地沥青状态快照（不可变，外部只读）。
 *
 * @property spec 当前地沥青规格；未设纯度时纯度恒 0、目数恒 80（判据⑥ Empty 口径）。
 * @property depth 墨色沉厚归一值，钳到 [0, 1]（判据③）。
 * @property bloom 纯度高于阈值时判起霜（判据④）。
 */
data class AsphaltState(
    val spec: AsphaltSpec,
    val depth: Float,
    val bloom: Boolean,
)

/** 事件封闭集合：地沥青发动作，沥青规则收口在 [InkasphaltHost]。 */
sealed interface InkasphaltEvent {

    /** 设沥青纯度；越界钳到 [0, 1]，同比同目幂等（判据①⑤）。 */
    data class SetPurity(val v: Float) : InkasphaltEvent

    /** 设研磨目数；越界钳到 [80, 600]，同目同比幂等（判据②⑤）。 */
    data class SetMesh(val n: Int) : InkasphaltEvent

    /** 复位到未设纯度态；累计统计不清零。 */
    data object Reset : InkasphaltEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 起霜 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkasphaltMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 纯度或目数越界被钳回。 */
    CLAMPED,

    /** 纯度高于阈值，墨色判起霜。 */
    BLOOM,

    /** 连续同比同目，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / bloom）/ Empty（未设纯度）/ Failed。 */
enum class InkasphaltStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
