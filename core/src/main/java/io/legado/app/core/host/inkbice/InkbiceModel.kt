package io.legado.app.core.host.inkbice

/**
 * 石青墨纯数据模型（为什么这样做：把蓝铜矿纯度与胶量比例折算成青碧沉着与是否剥落的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 石青规格（不可变，外部只读）。
 *
 * @property mineralRatio 矿粉比例，钳到 [0, 1]（判据①）。
 * @property binderRatio 胶量比例，钳到 [0, 1]（判据②）。
 */
data class BiceSpec(
    val mineralRatio: Float,
    val binderRatio: Float,
)

/**
 * 石青状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设矿粉时矿粉恒 0、胶量恒 0（判据⑥ Empty 口径）。
 * @property depth 青碧沉着归一值，按判据③折算并钳到 [0, 1]。
 * @property flaked 胶量比例 < 0.15 时判为剥落（判据④）。
 */
data class BiceState(
    val spec: BiceSpec,
    val depth: Float,
    val flaked: Boolean,
)

/** 事件封闭集合：石青发动作，矿粉 / 胶量规则收口在 [InkbiceHost]。 */
sealed interface InkbiceEvent {

    /** 设矿粉比例；越界钳到 [0, 1]，连续同矿粉同胶量幂等（判据①⑤）。 */
    data class SetMineral(val v: Float) : InkbiceEvent

    /** 设胶量比例；越界钳到 [0, 1]，连续同胶量同矿粉幂等（判据②⑤）。 */
    data class SetBinder(val v: Float) : InkbiceEvent

    /** 复位到未设矿粉态；累计统计不清零。 */
    data object Reset : InkbiceEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 剥落 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkbiceMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 矿粉或胶量越界被钳回区间。 */
    CLAMPED,

    /** 胶量比例 < 0.15，判为剥落。 */
    FLAKED,

    /** 连续同矿粉同胶量，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / flaked）/ Empty（未设矿粉）/ Failed。 */
enum class InkbiceStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
