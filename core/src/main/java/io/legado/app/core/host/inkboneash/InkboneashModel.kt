package io.legado.app.core.host.inkboneash

/**
 * 骨白纯数据模型（为什么这样做：把骨灰纯度与胶量比例折算成暖白柔光与是否发黄的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 骨白规格（不可变，外部只读）。
 *
 * @property ashRatio 骨灰比例，钳到 [0, 1]（判据①）。
 * @property binderRatio 胶量比例，钳到 [0, 1]（判据②）。
 */
data class BoneashSpec(
    val ashRatio: Float,
    val binderRatio: Float,
)

/**
 * 骨白状态快照（不可变，外部只读）。
 *
 * @property spec 当前骨白规格；未设骨灰时两比例恒 0f（判据⑥ Empty 口径）。
 * @property cream 暖白柔光归一值，钳到 [0, 1]（判据③）。
 * @property yellowed 胶量比例严格大于 0.75 时判发黄（判据④）。
 */
data class BoneashState(
    val spec: BoneashSpec,
    val cream: Float,
    val yellowed: Boolean,
)

/** 事件封闭集合：骨白发动作，柔光规则收口在 [InkboneashHost]。 */
sealed interface InkboneashEvent {

    /** 设骨灰比例；越界钳到 [0, 1]，连续同灰同胶幂等（判据①⑤）。 */
    data class SetAsh(val v: Float) : InkboneashEvent

    /** 设胶量比例；越界钳到 [0, 1]，连续同胶同灰幂等（判据②⑤）。 */
    data class SetBinder(val v: Float) : InkboneashEvent

    /** 复位到未设骨灰态；累计统计不清零。 */
    data object Reset : InkboneashEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发黄 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkboneashMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 骨灰或胶量比例越界被钳回。 */
    CLAMPED,

    /** 胶量落发黄闸门以内，判发黄。 */
    YELLOWED,

    /** 连续同灰同胶，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / yellowed）/ Empty（未设骨灰）/ Failed。 */
enum class InkboneashStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
