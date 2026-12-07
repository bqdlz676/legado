package io.legado.app.core.host.shelfvitta2

/**
 * 束带饰（vitta）纯数据模型（为什么这样做：把束数、带宽与折算出的匝感 / 是否散边收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 束带饰规格（不可变，外部只读）。
 *
 * @property bands 束数，钳到 [1, 7]，越界计 clamped（判据①）。
 * @property ribbonMm 带宽（毫米），钳到 [10, 70]，越界计 clamped（判据②）。
 */
data class Vitta2Spec(
    val bands: Int,
    val ribbonMm: Int,
)

/**
 * 束带饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property fillet 匝感 = 束数/7×0.45 + 带宽/70×0.55，取 min(1) 后钳到 [0,1]（判据③）。
 * @property frayed 是否散边；带宽严格小于 20mm 时 frayed=true，计 frayed（判据④）。
 */
data class Vitta2State(
    val spec: Vitta2Spec,
    val fillet: Float,
    val frayed: Boolean,
)

/** 事件封闭集合：束带饰侧发动作，钳制、散边与幂等校验规则收口在 [ShelfVitta2Host]。 */
sealed interface Shelfvitta2Event {

    /** 设束数；钳到 [1, 7]，越界计 clamped（判据①）。 */
    data class SetBands(val n: Int) : Shelfvitta2Event

    /** 设带宽（毫米）；钳到 [10, 70]，未设束数前被拒（判据②⑥）。 */
    data class SetRibbon(val mm: Int) : Shelfvitta2Event

    /** 复位到未设束数态；累计统计不清零。 */
    data object Reset : Shelfvitta2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 散边 / 同值幂等 / 被拒 / 非法输入。 */
enum class ShelfVitta2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 束数或带宽越界被钳回区间。 */
    CLAMPED,

    /** 带宽 < 20mm，束带散边。 */
    FRAYED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设束数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参全 Int，此标记仅为枚举收口保留，不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / frayed）/ Empty（未设束数）/ Failed。 */
enum class ShelfVitta2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
