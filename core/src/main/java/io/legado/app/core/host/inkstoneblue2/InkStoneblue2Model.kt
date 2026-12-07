package io.legado.app.core.host.inkstoneblue2

/**
 * 石青蓝纯数据模型（为什么这样做：把矿份、石青比折算成青灰调与是否显粒的不可变快照；
 * 适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 石青蓝规格（不可变，外部只读）。
 *
 * @property mineral 矿份，钳到 [0, 20]，越界计 clamped（判据①）。
 * @property azuriteRatio 石青比，钳到 [0, 1]，越界计 clamped；非有限值落 Failed（判据②）。
 */
data class Stoneblue2Spec(
    val mineral: Int,
    val azuriteRatio: Float,
)

/**
 * 石青蓝状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设矿份时矿份恒 0、石青比 0f（判据⑥ Empty 口径）。
 * @property slate 青灰调 = 矿份/20×0.6 + 石青比×0.4，取 min(1) 后钳到 [0,1]（判据③）。
 * @property grainy 石青比 < 0.18f 判显粒（判据④）。
 */
data class Stoneblue2State(
    val spec: Stoneblue2Spec,
    val slate: Float,
    val grainy: Boolean,
)

/** 事件封闭集合：配色侧发动作，钳制、显粒与幂等校验规则收口在 [InkStoneblue2Host]。 */
sealed interface Inkstoneblue2Event {

    /** 设矿份；钳到 [0, 20]，越界计 clamped（判据①⑤）。 */
    data class SetMineral(val n: Int) : Inkstoneblue2Event

    /** 设石青比；钳到 [0, 1]，NaN / ±Inf 落 Failed（判据②⑤）。 */
    data class SetAzurite(val v: Float) : Inkstoneblue2Event

    /** 复位到未设矿份态；累计统计不清零。 */
    data object Reset : Inkstoneblue2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 显粒 / 同值幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class Inkstoneblue2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 矿份或石青比越界被钳回区间。 */
    CLAMPED,

    /** 石青比低于显粒阈值，判显粒。 */
    GRAINY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / grainy）/ Empty（未设矿份）/ Failed。 */
enum class Inkstoneblue2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
