package io.legado.app.core.host.shelfarmilla2

/**
 * 环饰（armilla）纯数据模型（为什么这样做：把环数、带宽与折算出的环感 / 是否松脱
 * 收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 环饰规格（不可变，外部只读）。
 *
 * @property rings 环数，钳到 [1, 6]，越界计 clamped（判据①）。
 * @property bandMm 带宽（毫米），钳到 [12, 72]，越界计 clamped（判据②）。
 */
data class Armilla2Spec(
    val rings: Int,
    val bandMm: Int,
)

/**
 * 环饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property bangle 环感 = 环数/6×0.45 + 带宽/72×0.55，取 min(1) 后钳到 [0,1]（判据③）。
 * @property loose 是否松脱；带宽严格小于 24 毫米时 loose=true，计 loose（判据④）。
 */
data class Armilla2State(
    val spec: Armilla2Spec,
    val bangle: Float,
    val loose: Boolean,
)

/** 事件封闭集合：环饰侧发动作，钳制、松脱与幂等校验规则收口在 [ShelfArmilla2Host]。 */
sealed interface Shelfarmilla2Event {

    /** 设环数；钳到 [1, 6]，越界计 clamped（判据①）。 */
    data class SetRings(val n: Int) : Shelfarmilla2Event

    /** 设带宽（毫米）；钳到 [12, 72]，越界计 clamped（判据②）。 */
    data class SetBand(val mm: Int) : Shelfarmilla2Event

    /** 复位到未设环数态；累计统计不清零。 */
    data object Reset : Shelfarmilla2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 松脱 / 同值幂等 / 被拒 / 非法输入。 */
enum class Shelfarmilla2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 环数或带宽越界被钳回区间。 */
    CLAMPED,

    /** 带宽 < 24 毫米，环饰松脱。 */
    LOOSE,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设环数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参为 Int，此分支不可达，仅为契约对称保留）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / loose）/ Empty（未设环数）/ Failed。 */
enum class Shelfarmilla2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
