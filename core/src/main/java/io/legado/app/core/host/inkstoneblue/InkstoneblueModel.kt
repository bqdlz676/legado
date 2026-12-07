package io.legado.app.core.host.inkstoneblue

/**
 * 石青（stone blue）纯数据模型（为什么这样做：把石青份、胶比与折算出的冷调深度 / 是否颗粒
 * 收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 石青规格（不可变，外部只读）。
 *
 * @property azuriteParts 石青份，钳到 [0, 14]，越界计 clamped（判据①）。
 * @property binderRatio 胶比，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class StoneblueSpec(
    val azuriteParts: Int,
    val binderRatio: Float,
)

/**
 * 石青状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property coolness 冷调深度 = 石青份/14×0.65 + (1−胶比)×0.35，取 min(1) 后钳到 [0,1]（判据③）。
 * @property granulating 是否颗粒；胶比 < 0.18 时 granulating=true，计 granulating（判据④）。
 */
data class StoneblueState(
    val spec: StoneblueSpec,
    val coolness: Float,
    val granulating: Boolean,
)

/** 事件封闭集合：石青色侧发动作，钳制、颗粒与幂等校验规则收口在 [InkstoneblueHost]。 */
sealed interface InkstoneblueEvent {

    /** 设石青份；钳到 [0, 14]，越界计 clamped（判据①）。 */
    data class SetAzurite(val n: Int) : InkstoneblueEvent

    /** 设胶比；钳到 [0, 1]，非有限浮点落 Failed（判据②）。 */
    data class SetBinder(val v: Float) : InkstoneblueEvent

    /** 复位到未设石青份态；累计统计不清零。 */
    data object Reset : InkstoneblueEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 颗粒 / 同值幂等 / 被拒 / 非法输入。 */
enum class InkstoneblueMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 石青份或胶比越界被钳回区间。 */
    CLAMPED,

    /** 胶比 < 0.18，颜料呈颗粒状。 */
    GRANULATING,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设石青份 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / granulating）/ Empty（未设石青份）/ Failed。 */
enum class InkstoneblueStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
