package io.legado.app.core.host.readingvestiarium2

/**
 * 衣帽间（vestiarium）纯数据模型（为什么这样做：把挂钩数、长凳宽与折算出的收纳感 / 是否拥挤收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 衣帽间规格（不可变，外部只读）。
 *
 * @property pegs 挂钩数，钳到 [4, 24]，越界计 clamped（判据①）。
 * @property benchMm 长凳宽（毫米），钳到 [400, 2200]，越界计 clamped（判据②）。
 */
data class Vestiarium2Spec(
    val pegs: Int,
    val benchMm: Int,
)

/**
 * 衣帽间状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property wardrobe 收纳感 = 挂钩/24×0.45 + 长凳宽/2200×0.55，取 min(1) 后钳到 [0,1]（判据③）。
 * @property cluttered 是否拥挤；长凳宽严格小于 700mm 时 cluttered=true，计 cluttered（判据④）。
 */
data class Vestiarium2State(
    val spec: Vestiarium2Spec,
    val wardrobe: Float,
    val cluttered: Boolean,
)

/** 事件封闭集合：衣帽间侧发动作，钳制、拥挤与幂等校验规则收口在 [ReadingVestiarium2Host]。 */
sealed interface Readingvestiarium2Event {

    /** 设挂钩数；钳到 [4, 24]，越界计 clamped（判据①）。 */
    data class SetPegs(val n: Int) : Readingvestiarium2Event

    /** 设长凳宽（毫米）；钳到 [400, 2200]，未设挂钩数前被拒（判据②⑥）。 */
    data class SetBench(val mm: Int) : Readingvestiarium2Event

    /** 复位到未设挂钩数态；累计统计不清零。 */
    data object Reset : Readingvestiarium2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 拥挤 / 同值幂等 / 被拒 / 非法输入。 */
enum class ReadingVestiarium2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 挂钩数或长凳宽越界被钳回区间。 */
    CLAMPED,

    /** 长凳宽 < 700mm，衣帽间拥挤。 */
    CLUTTERED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设挂钩数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参全 Int，此标记仅为枚举收口保留，不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / cluttered）/ Empty（未设挂钩数）/ Failed。 */
enum class ReadingVestiarium2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
