package io.legado.app.core.host.inkburntumber2

/**
 * 熟赭土纯数据模型（为什么这样做：把焙烧度与锰比折算成太妃调 / 是否发灰收口成不可变快照；
 * 适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 熟赭土规格（不可变，外部只读）。
 *
 * @property roast 焙烧度，钳到 [0, 20]，越界计 clamped（判据①）。
 * @property manganeseRatio 锰比，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class Burntumber2Spec(
    val roast: Int,
    val manganeseRatio: Float,
)

/**
 * 熟赭土状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property toffee 太妃调 = 焙烧/20×0.65 + 锰比×0.35，取 min(1) 后钳到 [0,1]（判据③）。
 * @property ashy 是否发灰；锰比 < 0.2 时 ashy=true，计 ashy（判据④）。
 */
data class Burntumber2State(
    val spec: Burntumber2Spec,
    val toffee: Float,
    val ashy: Boolean,
)

/** 事件封闭集合：赭土发动作，钳制、发灰与幂等校验规则收口在 [InkBurntumber2Host]。 */
sealed interface Inkburntumber2Event {

    /** 设焙烧度；钳到 [0, 20]，越界计 clamped（判据①）。 */
    data class SetRoast(val n: Int) : Inkburntumber2Event

    /** 设锰比；钳到 [0, 1]，须先设焙烧度，非有限浮点落 Failed（判据②⑤）。 */
    data class SetManganese(val v: Float) : Inkburntumber2Event

    /** 复位到未设焙烧态；累计统计不清零。 */
    data object Reset : Inkburntumber2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 发灰 / 同值幂等 / 被拒 / 非法输入。 */
enum class Inkburntumber2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 焙烧度或锰比越界被钳回区间。 */
    CLAMPED,

    /** 锰比 < 0.2，赭土被冲淡发灰。 */
    ASHY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设焙烧度 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / ashy）/ Empty（未设焙烧）/ Failed。 */
enum class Inkburntumber2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
