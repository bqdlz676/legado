package io.legado.app.core.host.inkcobalt3

/**
 * 钴蓝（cobalt）纯数据模型（为什么这样做：把熔块数、钴比与折算出的宝蓝调 / 是否花斑收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 钴蓝规格（不可变，外部只读）。
 *
 * @property frit 熔块数，钳到 [0, 16]，越界计 clamped（判据①）。
 * @property cobaltRatio 钴掺入比例，钳到 [0, 1]，非有限值落 Failed（判据②）。
 */
data class Cobalt3Spec(
    val frit: Int,
    val cobaltRatio: Float,
)

/**
 * 钴蓝状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property royalBlue 宝蓝调 = 熔块/16×0.55 + 钴比×0.45，取 min(1) 后钳到 [0,1]（判据③）。
 * @property streaky 是否花斑；钴比 > 0.92 时 streaky=true，计 streaky（判据④）。
 */
data class Cobalt3State(
    val spec: Cobalt3Spec,
    val royalBlue: Float,
    val streaky: Boolean,
)

/** 事件封闭集合：钴蓝侧发动作，钳制、花斑与幂等校验规则收口在 [Inkcobalt3Host]。 */
sealed interface Inkcobalt3Event {

    /** 设熔块数；钳到 [0, 16]，越界计 clamped（判据①）。 */
    data class SetFrit(val n: Int) : Inkcobalt3Event

    /** 设钴掺入比例；钳到 [0, 1]，非有限值落 Failed（判据②）。 */
    data class SetCobalt(val v: Float) : Inkcobalt3Event

    /** 复位到未设熔块态；累计统计不清零。 */
    data object Reset : Inkcobalt3Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 花斑 / 同值幂等 / 被拒 / 非法输入。 */
enum class Inkcobalt3Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 熔块或钴比越界被钳回区间。 */
    CLAMPED,

    /** 钴比 > 0.92，釉面起花斑。 */
    STREAKY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设熔块 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / streaky）/ Empty（未设熔块）/ Failed。 */
enum class Inkcobalt3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
