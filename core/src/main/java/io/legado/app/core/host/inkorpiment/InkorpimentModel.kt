package io.legado.app.core.host.inkorpiment

/**
 * 雌黄墨纯数据模型（为什么这样做：把雌黄量与胶比重折算成藤黄调与是否絮凝的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 雌黄墨规格（不可变，外部只读）。
 *
 * @property orpimentG 雌黄量（g），钳到 [0, 60]（判据①）。
 * @property glueDensity 胶比重，钳到 [0, 1]（判据②）。
 */
data class OrpimentSpec(
    val orpimentG: Float,
    val glueDensity: Float,
)

/**
 * 雌黄墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前雌黄墨规格；未设雌黄量时雌黄 0、胶比重 0（判据⑥ Empty 口径）。
 * @property yellowTone 藤黄调归一值，钳到 [0, 1]（判据③）。
 * @property flocculent 胶比重严格大于 0.85 时判为絮凝（判据④）。
 */
data class OrpimentState(
    val spec: OrpimentSpec,
    val yellowTone: Float,
    val flocculent: Boolean,
)

/** 事件封闭集合：雌黄墨发动作，藤黄调规则收口在 [InkorpimentHost]。 */
sealed interface InkorpimentEvent {

    /** 设雌黄量；越界钳到 [0, 60]，连续同雌黄同胶比重幂等（判据①⑤）。 */
    data class SetOrpiment(val g: Float) : InkorpimentEvent

    /** 设胶比重；越界钳到 [0, 1]，连续同胶比重同雌黄幂等（判据②⑤）。 */
    data class SetGlue(val d: Float) : InkorpimentEvent

    /** 复位到未设雌黄量态；累计统计不清零。 */
    data object Reset : InkorpimentEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 絮凝 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkorpimentMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 雌黄量或胶比重越界被钳回。 */
    CLAMPED,

    /** 胶比重过高，墨液判絮凝。 */
    FLOCCULENT,

    /** 连续同雌黄同胶比重，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / flocculent）/ Empty（未设雌黄）/ Failed。 */
enum class InkorpimentStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
