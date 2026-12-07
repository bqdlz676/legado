package io.legado.app.core.host.inkterreverte2

/**
 * 土绿（terre verte）纯数据模型（为什么这样做：把土份、铁比与折算出的橄榄调 / 是否发浑收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 土绿规格（不可变，外部只读）。
 *
 * @property earthParts 土份，钳到 [0, 16]，越界计 clamped（判据①）。
 * @property ironRatio 铁比，钳到 [0, 1]，越界计 clamped；非有限浮点落 Failed（判据②）。
 */
data class Terreverte2Spec(
    val earthParts: Int,
    val ironRatio: Float,
)

/**
 * 土绿状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property olive 橄榄调 = 土份/16×0.7 + 铁比×0.3，取 min(1) 后钳到 [0,1]（判据③）。
 * @property muddy 是否发浑；铁比 > 0.65 时 muddy=true，计 muddy（判据④）。
 */
data class Terreverte2State(
    val spec: Terreverte2Spec,
    val olive: Float,
    val muddy: Boolean,
)

/** 事件封闭集合：土绿侧发动作，钳制、发浑与幂等校验规则收口在 [Inkterreverte2Host]。 */
sealed interface Inkterreverte2Event {

    /** 设土份；钳到 [0, 16]，越界计 clamped（判据①）。 */
    data class SetEarth(val n: Int) : Inkterreverte2Event

    /** 设铁比；钳到 [0, 1]；NaN / Inf 落 Failed（判据②）。 */
    data class SetIron(val v: Float) : Inkterreverte2Event

    /** 复位到未设土份态；累计统计不清零。 */
    data object Reset : Inkterreverte2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 发浑 / 同值幂等 / 被拒 / 非法输入。 */
enum class Inkterreverte2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 土份或铁比越界被钳回区间。 */
    CLAMPED,

    /** 铁比 > 0.65，土绿发浑欠净。 */
    MUDDY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设土份 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / muddy）/ Empty（未设土份）/ Failed。 */
enum class Inkterreverte2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
