package io.legado.app.core.host.inkvandyke3

/**
 * 凡戴克棕（vandyke brown）纯数据模型（为什么这样做：把赭土量、沥青比与折算出的褐调 / 是否烟黑
 * 收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 凡戴克棕规格（不可变，外部只读）。
 *
 * @property umber 赭土量，钳到 [0, 24]，越界计 clamped（判据①）。
 * @property bitumenRatio 沥青比例，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class Vandyke3Spec(
    val umber: Int,
    val bitumenRatio: Float,
)

/**
 * 凡戴克棕状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property sepia 褐调 = 赭土/24×0.65 + 沥青比×0.35，取 min(1) 后钳到 [0,1]（判据③）。
 * @property sooty 是否烟黑；沥青比严格大于 0.82 时 sooty=true，计 sooty（判据④）。
 */
data class Vandyke3State(
    val spec: Vandyke3Spec,
    val sepia: Float,
    val sooty: Boolean,
)

/** 事件封闭集合：凡戴克棕侧发动作，钳制、烟黑与幂等校验规则收口在 [InkVandyke3Host]。 */
sealed interface Inkvandyke3Event {

    /** 设赭土量；钳到 [0, 24]，越界计 clamped（判据①）。 */
    data class SetUmber(val n: Int) : Inkvandyke3Event

    /** 设沥青比例；钳到 [0, 1]，非有限值落 Failed，越界计 clamped（判据②）。 */
    data class SetBitumen(val v: Float) : Inkvandyke3Event

    /** 复位到未设赭土态；累计统计不清零。 */
    data object Reset : Inkvandyke3Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 烟黑 / 同值幂等 / 被拒 / 非法输入。 */
enum class Inkvandyke3Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 赭土量或沥青比越界被钳回区间。 */
    CLAMPED,

    /** 沥青比 > 0.82，褐调烟黑。 */
    SOOTY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设赭土 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / sooty）/ Empty（未设赭土）/ Failed。 */
enum class Inkvandyke3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
