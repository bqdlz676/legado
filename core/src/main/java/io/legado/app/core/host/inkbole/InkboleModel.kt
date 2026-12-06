package io.legado.app.core.host.inkbole

/**
 * 红土墨纯数据模型（为什么这样做：把红土量与淘洗次数折算成土朱匀净度与是否夹砂的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 红土墨规格（不可变，外部只读）。
 *
 * @property boleG 红土量（g），钳到 [0, 120]（判据①）。
 * @property washingTimes 淘洗次数，钳到 [0, 6]（判据②）。
 */
data class BoleSpec(
    val boleG: Float,
    val washingTimes: Int,
)

/**
 * 红土墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前红土墨规格；未设红土时红土量恒 0、淘洗 0（判据⑥ Empty 口径）。
 * @property fineness 土朱匀净度归一值，钳到 [0, 1]（判据③）。
 * @property sandy 淘洗次数不大于 1 时判为夹砂（判据④）。
 */
data class BoleState(
    val spec: BoleSpec,
    val fineness: Float,
    val sandy: Boolean,
)

/** 事件封闭集合：红土墨发动作，墨色规则收口在 [InkboleHost]。 */
sealed interface InkboleEvent {

    /** 设红土量；越界钳到 [0, 120]，连续同土量同淘洗幂等（判据①⑤）。 */
    data class SetBole(val g: Float) : InkboleEvent

    /** 设淘洗次数；越界钳到 [0, 6]，连续同淘洗同土量幂等（判据②⑤）。 */
    data class SetWash(val n: Int) : InkboleEvent

    /** 复位到未设红土态；累计统计不清零。 */
    data object Reset : InkboleEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 夹砂 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkboleMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 土量或淘洗次数越界被钳回。 */
    CLAMPED,

    /** 淘洗不足，墨料判夹砂。 */
    SANDY,

    /** 连续同土量同淘洗，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / sandy）/ Empty（未设红土）/ Failed。 */
enum class InkboleStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
