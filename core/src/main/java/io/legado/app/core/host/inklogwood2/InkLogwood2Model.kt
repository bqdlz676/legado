package io.legado.app.core.host.inklogwood2

/**
 * 苏木（logwood）纯数据模型（为什么这样做：把木片数、苏木红比与折算出的酒红调 / 是否浮粉收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 苏木规格（不可变，外部只读）。
 *
 * @property chips 木片数，钳到 [0, 16]，越界计 clamped（判据①）。
 * @property hematinRatio 苏木红比，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class Logwood2Spec(
    val chips: Int,
    val hematinRatio: Float,
)

/**
 * 苏木状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property maroon 酒红调 = 木片/16×0.6 + 苏木红比×0.4，取 min(1) 后钳到 [0,1]（判据③）。
 * @property chalky 是否浮粉；苏木红比 < 0.24 时 chalky=true，计 chalky（判据④，0.24 不判）。
 */
data class Logwood2State(
    val spec: Logwood2Spec,
    val maroon: Float,
    val chalky: Boolean,
)

/** 事件封闭集合：苏木侧发动作，钳制、浮粉与幂等校验规则收口在 [InkLogwood2Host]。 */
sealed interface Inklogwood2Event {

    /** 设木片数；钳到 [0, 16]，越界计 clamped（判据①）。 */
    data class SetChips(val n: Int) : Inklogwood2Event

    /** 设苏木红比；钳到 [0, 1]，越界计 clamped；未设木片数时拒入（判据②）。 */
    data class SetHematin(val v: Float) : Inklogwood2Event

    /** 复位到未设木片态；累计统计不清零。 */
    data object Reset : Inklogwood2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 浮粉 / 同值幂等 / 被拒 / 非法输入。 */
enum class Inklogwood2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 木片数或苏木红比越界被钳回区间。 */
    CLAMPED,

    /** 苏木红比 < 0.24，酒红浮粉发白。 */
    CHALKY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设木片 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点（NaN / Inf）输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / chalky）/ Empty（未设木片）/ Failed。 */
enum class Inklogwood2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
