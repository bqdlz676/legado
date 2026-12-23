package io.legado.app.core.host.inkmadder

/**
 * 茜草墨纯数据模型（为什么这样做：把根龄与浸提遍数折算成红调纯度与是否发暗的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 茜草墨规格（不可变，外部只读）。
 *
 * @property rootAgeYears 根龄（年），钳到 [1, 15]（判据①）。
 * @property extractPasses 浸提遍数，钳到 [1, 12]（判据②）。
 */
data class MadderSpec(
    val rootAgeYears: Int,
    val extractPasses: Int,
)

/**
 * 茜草墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前茜草墨规格；未设根龄时根龄恒下限 1、遍数恒下限 1（判据⑥ Empty 口径）。
 * @property purity 红调纯度，按判据③折算并钳到 [0, 1]。
 * @property darkened 根龄 > 8 时判为发暗（判据④）。
 */
data class MadderState(
    val spec: MadderSpec,
    val purity: Float,
    val darkened: Boolean,
)

/** 事件封闭集合：茜草墨发动作，根龄 / 遍数规则收口在 [InkmadderHost]。 */
sealed interface InkmadderEvent {

    /** 设根龄（年）；越界钳到 [1, 15]，连续同龄同遍幂等（判据①⑤）。 */
    data class SetAge(val n: Int) : InkmadderEvent

    /** 设浸提遍数；越界钳到 [1, 12]，连续同遍同龄幂等（判据②⑤）。 */
    data class SetPasses(val n: Int) : InkmadderEvent

    /** 复位到未设根龄态；累计统计不清零。 */
    data object Reset : InkmadderEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发暗 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkmadderMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 根龄或遍数越界被钳回区间。 */
    CLAMPED,

    /** 根龄 > 8，判为发暗。 */
    DARKENED,

    /** 连续同龄同遍，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed（本包输入恒为 Int，预留收口）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / darkened）/ Empty（未设根龄）/ Failed。 */
enum class InkmadderStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
