package io.legado.app.core.host.inkheliotrope2

/**
 * 天芥紫（heliotrope）纯数据模型（为什么这样做：把花瓣数、品红比与折算出的丁香调 / 是否发淡
 * 收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 天芥紫规格（不可变，外部只读）。
 *
 * @property petals 花瓣数，钳到 [0, 16]，越界计 clamped（判据①）。
 * @property magentaRatio 品红掺入比例，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class Heliotrope2Spec(
    val petals: Int,
    val magentaRatio: Float,
)

/**
 * 天芥紫状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property lilac 丁香调 = 花瓣/16×0.6 + 品红比×0.4，取 min(1) 后钳到 [0,1]（判据③）。
 * @property washed 是否发淡；品红比严格大于 0.85 时 washed=true，计 washed（判据④）。
 */
data class Heliotrope2State(
    val spec: Heliotrope2Spec,
    val lilac: Float,
    val washed: Boolean,
)

/** 事件封闭集合：天芥紫侧发动作，钳制、发淡与幂等校验规则收口在 [InkHeliotrope2Host]。 */
sealed interface Inkheliotrope2Event {

    /** 设花瓣数；钳到 [0, 16]，越界计 clamped（判据①）。 */
    data class SetPetals(val n: Int) : Inkheliotrope2Event

    /** 设品红掺入比例；钳到 [0, 1]，非有限值落 Failed（判据②）。 */
    data class SetMagenta(val v: Float) : Inkheliotrope2Event

    /** 复位到未设花瓣态；累计统计不清零。 */
    data object Reset : Inkheliotrope2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 发淡 / 同值幂等 / 被拒 / 非法输入。 */
enum class Inkheliotrope2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 花瓣数或品红比越界被钳回区间。 */
    CLAMPED,

    /** 品红比 > 0.85，天芥紫被冲淡发淡。 */
    WASHED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设花瓣 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / washed）/ Empty（未设花瓣）/ Failed。 */
enum class Inkheliotrope2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
