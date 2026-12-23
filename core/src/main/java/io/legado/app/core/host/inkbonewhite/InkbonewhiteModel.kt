package io.legado.app.core.host.inkbonewhite

/**
 * 骨白纯数据模型（为什么这样做：把骨灰白度与胶薄度折算成象牙温润感与是否发青的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 骨白规格（不可变，外部只读）。
 *
 * @property whiteness 骨灰白度，钳到 [0, 1]（判据①）。
 * @property glueThinness 胶薄度，钳到 [0, 1]（判据②）。
 */
data class BonewhiteSpec(
    val whiteness: Float,
    val glueThinness: Float,
)

/**
 * 骨白状态快照（不可变，外部只读）。
 *
 * @property spec 当前骨白规格；未设白度时白度恒 0、胶薄度 0（判据⑥ Empty 口径）。
 * @property ivory 象牙温润感，按判据③折算并钳到 [0, 1]。
 * @property bluish 白度 < 0.35 判为发青（判据④）。
 */
data class BonewhiteState(
    val spec: BonewhiteSpec,
    val ivory: Float,
    val bluish: Boolean,
)

/** 事件封闭集合：骨白发动作，白度 / 胶薄度规则收口在 [InkbonewhiteHost]。 */
sealed interface InkbonewhiteEvent {

    /** 设骨灰白度；越界钳到 [0, 1]，同白度同胶薄度幂等（判据①⑤）。 */
    data class SetWhite(val v: Float) : InkbonewhiteEvent

    /** 设胶薄度；越界钳到 [0, 1]，同胶薄度同白度幂等（判据②⑤）。 */
    data class SetThin(val v: Float) : InkbonewhiteEvent

    /** 复位到未设白度态；累计统计不清零。 */
    data object Reset : InkbonewhiteEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发青 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkbonewhiteMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 白度或胶薄度越界被钳回。 */
    CLAMPED,

    /** 白度低于发青阈值，判发青。 */
    BLUISH,

    /** 同白度同胶薄度，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / bluish）/ Empty（未设白度）/ Failed。 */
enum class InkbonewhiteStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
