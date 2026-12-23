package io.legado.app.core.host.inkspiritblue

/**
 * 酒精蓝纯数据模型（为什么这样做：把酒精份数、胶比与折算出的清澈度 / 是否晕散收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 酒精蓝规格（不可变，外部只读）。
 *
 * @property spiritParts 酒精份数，钳到 [0, 16]，越界计 clamped（判据①）。
 * @property gumRatio 胶比，钳到 [0, 1]，越界计 clamped；非有限值落 Failed（判据②）。
 */
data class SpiritblueSpec(
    val spiritParts: Int,
    val gumRatio: Float,
)

/**
 * 酒精蓝状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property clarity 清澈度 = 酒精份/16×0.6 + (1−胶比)×0.4，取 min(1) 后钳到 [0,1]（判据③）。
 * @property blooming 是否晕散；胶比 > 0.7 时 blooming=true，计 blooming（判据④）。
 */
data class SpiritblueState(
    val spec: SpiritblueSpec,
    val clarity: Float,
    val blooming: Boolean,
)

/** 事件封闭集合：配色侧发动作，钳制、晕散与幂等校验规则收口在 [InkspiritblueHost]。 */
sealed interface InkspiritblueEvent {

    /** 设酒精份数；钳到 [0, 16]，越界计 clamped（判据①）。 */
    data class SetSpirit(val n: Int) : InkspiritblueEvent

    /** 设胶比；钳到 [0, 1]，NaN / 无穷大落 Failed（判据②）。 */
    data class SetGum(val v: Float) : InkspiritblueEvent

    /** 复位到未设酒精份态；累计统计不清零。 */
    data object Reset : InkspiritblueEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 晕散 / 同值幂等 / 被拒 / 非法输入。 */
enum class InkspiritblueMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 酒精份或胶比越界被钳回区间。 */
    CLAMPED,

    /** 胶比 > 0.7，墨色被胶牵着晕开。 */
    BLOOMING,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设酒精份 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / blooming）/ Empty（未设酒精份）/ Failed。 */
enum class InkspiritblueStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
