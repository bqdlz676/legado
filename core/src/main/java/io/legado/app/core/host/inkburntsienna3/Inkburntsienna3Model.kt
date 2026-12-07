package io.legado.app.core.host.inkburntsienna3

/**
 * 熟赭配色纯数据模型（为什么这样做：把烧结度、铁比与折算出的赭红调 / 是否发粉收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 熟赭规格（不可变，外部只读）。
 *
 * @property sinter 烧结度，钳到 [0, 15]，越界计 clamped（判据①）。
 * @property ironRatio 铁比，钳到 [0, 1]，越界计 clamped；非有限浮点落 Failed（判据②）。
 */
data class Burntsienna3Spec(
    val sinter: Int,
    val ironRatio: Float,
)

/**
 * 熟赭状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property russet 赭红调 = 烧结/15×0.6 + 铁比×0.4，取 min(1) 后钳到 [0,1]（判据③）。
 * @property chalky 是否发粉；铁比严格小于 0.25 时 chalky=true，计 chalky（判据④）。
 */
data class Burntsienna3State(
    val spec: Burntsienna3Spec,
    val russet: Float,
    val chalky: Boolean,
)

/** 事件封闭集合：熟赭侧发动作，钳制、发粉与幂等校验规则收口在 [InkBurntsienna3Host]。 */
sealed interface Inkburntsienna3Event {

    /** 设烧结度；钳到 [0, 15]，越界计 clamped（判据①）。 */
    data class SetSinter(val n: Int) : Inkburntsienna3Event

    /** 设铁比；钳到 [0, 1]，未设烧结前被拒；非有限浮点落 Failed（判据②⑥）。 */
    data class SetIron(val v: Float) : Inkburntsienna3Event

    /** 复位到未设烧结态；累计统计不清零。 */
    data object Reset : Inkburntsienna3Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 发粉 / 同值幂等 / 被拒 / 非法输入。 */
enum class Inkburntsienna3Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 烧结度或铁比越界被钳回区间。 */
    CLAMPED,

    /** 铁比 < 0.25，赭红发粉。 */
    CHALKY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设烧结 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / chalky）/ Empty（未设烧结）/ Failed。 */
enum class Inkburntsienna3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
