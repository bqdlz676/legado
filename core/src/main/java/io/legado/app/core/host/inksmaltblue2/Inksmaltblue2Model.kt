package io.legado.app.core.host.inksmaltblue2

/**
 * 钴玻璃蓝（smalt）纯数据模型（为什么这样做：把研磨度、钴比与折算出的玻璃光泽 / 是否粗砺收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 钴玻璃蓝规格（不可变，外部只读）。
 *
 * @property mill 研磨度，钳到 [0, 24]，越界计 clamped（判据①）。
 * @property cobaltRatio 钴比，钳到 [0, 1]，越界计 clamped；非有限浮点落 Failed（判据②）。
 */
data class Smaltblue2Spec(
    val mill: Int,
    val cobaltRatio: Float,
)

/**
 * 钴玻璃蓝状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property vitreous 玻璃光泽 = 研磨/24×0.65 + 钴比×0.35，取 min(1) 后钳到 [0,1]（判据③）。
 * @property gritty 是否粗砺；钴比严格大于 0.85 时 gritty=true，计 gritty（判据④）。
 */
data class Smaltblue2State(
    val spec: Smaltblue2Spec,
    val vitreous: Float,
    val gritty: Boolean,
)

/** 事件封闭集合：钴蓝侧发动作，钳制、粗砺与幂等校验规则收口在 [InkSmaltblue2Host]。 */
sealed interface Inksmaltblue2Event {

    /** 设研磨度；钳到 [0, 24]，越界计 clamped（判据①）。 */
    data class SetMill(val n: Int) : Inksmaltblue2Event

    /** 设钴比；钳到 [0, 1]，非有限浮点落 Failed，未设研磨前被拒（判据②⑥）。 */
    data class SetCobalt(val v: Float) : Inksmaltblue2Event

    /** 复位到未设研磨态；累计统计不清零。 */
    data object Reset : Inksmaltblue2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 粗砺 / 同值幂等 / 被拒 / 非法输入。 */
enum class Inksmaltblue2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 研磨度或钴比越界被钳回区间。 */
    CLAMPED,

    /** 钴比 > 0.85，釉面粗砺。 */
    GRITTY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设研磨 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / gritty）/ Empty（未设研磨）/ Failed。 */
enum class Inksmaltblue2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
