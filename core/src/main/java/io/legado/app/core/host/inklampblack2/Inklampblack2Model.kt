package io.legado.app.core.host.inklampblack2

/**
 * 灯黑（lamp black2）纯数据模型（为什么这样做：把烟炱份、油比与折算出的黑密度 / 是否偏褐收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 灯黑规格（不可变，外部只读）。
 *
 * @property sootParts 烟炱份，钳到 [0, 20]，越界计 clamped（判据①）。
 * @property oilRatio 油比，钳到 [0, 1]，越界计 clamped；非有限值落 Failed（判据②）。
 */
data class Lampblack2Spec(
    val sootParts: Int,
    val oilRatio: Float,
)

/**
 * 灯黑状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property density 黑密度 = 烟炱份/20×0.8 + 油比×0.2，取 min(1) 后钳到 [0,1]（判据③）。
 * @property brownish 是否偏褐；油比 > 0.5 时 brownish=true，计 brownish（判据④）。
 */
data class Lampblack2State(
    val spec: Lampblack2Spec,
    val density: Float,
    val brownish: Boolean,
)

/** 事件封闭集合：灯黑侧发动作，钳制、偏褐与幂等校验规则收口在 [Inklampblack2Host]。 */
sealed interface Inklampblack2Event {

    /** 设烟炱份；钳到 [0, 20]，越界计 clamped（判据①）。 */
    data class SetSoot(val n: Int) : Inklampblack2Event

    /** 设油比；钳到 [0, 1]，NaN / 无穷大落 Failed（判据②）。 */
    data class SetOil(val v: Float) : Inklampblack2Event

    /** 复位到未设烟炱态；累计统计不清零。 */
    data object Reset : Inklampblack2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 偏褐 / 同值幂等 / 被拒 / 非法输入。 */
enum class Inklampblack2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 烟炱份或油比越界被钳回区间。 */
    CLAMPED,

    /** 油比 > 0.5，灯黑偏褐。 */
    BROWNISH,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设烟炱 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / brownish）/ Empty（未设烟炱份）/ Failed。 */
enum class Inklampblack2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
