package io.legado.app.core.host.inkmummy

/**
 * 木乃伊棕墨纯数据模型（为什么这样做：把树脂比例与研磨遍数折算成遮盖力与是否结块的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有颜料 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 棕墨规格（不可变，外部只读）。
 *
 * @property resinRatio 树脂比例，钳到 [0, 1]（判据①）。
 * @property grindPasses 研磨遍数，钳到 [0, 200]（判据②）。
 */
data class MummySpec(
    val resinRatio: Float,
    val grindPasses: Int,
)

/**
 * 棕墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前棕墨规格；未设树脂时比例恒 0、遍数恒 0（判据⑥ Empty 口径）。
 * @property opacity 遮盖力归一值，按判据③折算并钳到 [0, 1]。
 * @property clumped 研磨遍数严格小于 20 时判为结块（判据④）。
 */
data class MummyState(
    val spec: MummySpec,
    val opacity: Float,
    val clumped: Boolean,
)

/** 事件封闭集合：墨侧发动作，比例 / 遍数规则收口在 [InkmummyHost]。 */
sealed interface InkmummyEvent {

    /** 设树脂比例；越界钳到 [0, 1]，连续同比例同遍数幂等（判据①⑤）。 */
    data class SetRatio(val v: Float) : InkmummyEvent

    /** 设研磨遍数；越界钳到 [0, 200]，连续同遍数同比例幂等（判据②⑤）。 */
    data class SetPasses(val n: Int) : InkmummyEvent

    /** 复位到未设树脂态；累计统计不清零。 */
    data object Reset : InkmummyEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 结块 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkmummyMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 比例或遍数越界被钳回区间。 */
    CLAMPED,

    /** 遍数 < 20，判为结块。 */
    CLUMPED,

    /** 连续同比例同遍数，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / clumped）/ Empty（未设树脂）/ Failed。 */
enum class InkmummyStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
