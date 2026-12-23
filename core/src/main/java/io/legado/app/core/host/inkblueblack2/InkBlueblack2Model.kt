package io.legado.app.core.host.inkblueblack2

/**
 * 蓝黑（blue black）配色纯数据模型（为什么这样做：把碳黑成色、靛蓝掺入比与折算出的午夜调 /
 * 是否发浊收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 蓝黑规格（不可变，外部只读）。
 *
 * @property carbon 碳黑成色，钳到 [0, 22]，越界计 clamped（判据①）。
 * @property indigoRatio 靛蓝掺入比例，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class Blueblack2Spec(
    val carbon: Int,
    val indigoRatio: Float,
)

/**
 * 蓝黑状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property midnight 午夜调 = 碳黑/22×0.6 + 靛蓝比×0.4，取 min(1) 后钳到 [0,1]（判据③）。
 * @property muddy 是否发浊；靛蓝比严格大于 0.9 时 muddy=true，计 muddy（判据④）。
 */
data class Blueblack2State(
    val spec: Blueblack2Spec,
    val midnight: Float,
    val muddy: Boolean,
)

/** 事件封闭集合：配色侧发动作，钳制、发浊与幂等校验规则收口在 [InkBlueblack2Host]。 */
sealed interface Inkblueblack2Event {

    /** 设碳黑成色；钳到 [0, 22]，越界计 clamped（判据①）。 */
    data class SetCarbon(val n: Int) : Inkblueblack2Event

    /** 设靛蓝掺入比例；钳到 [0, 1]，非有限值落 Failed（判据②）。 */
    data class SetIndigo(val v: Float) : Inkblueblack2Event

    /** 复位到未设碳黑态；累计统计不清零。 */
    data object Reset : Inkblueblack2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 发浊 / 同值幂等 / 被拒 / 非法输入。 */
enum class Inkblueblack2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 碳黑或靛蓝比越界被钳回区间。 */
    CLAMPED,

    /** 靛蓝比 > 0.9，蓝黑被靛蓝冲开发浊。 */
    MUDDY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设碳黑 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / muddy）/ Empty（未设碳黑）/ Failed。 */
enum class Inkblueblack2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
