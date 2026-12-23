package io.legado.app.core.host.readingcartularium

/**
 * 档案房纯数据模型（为什么这样做：把案卷柜数、编年区间与折算出的调阅命中率 / 是否缺卷收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 档案房规格（不可变，外部只读）。
 *
 * @property cabinets 案卷柜数，钳到 [1, 140]，越界计 clamped（判据①）。
 * @property yearRange 编年区间跨度，钳到 [1, 200]，越界计 clamped（判据②）。
 */
data class CartulariumSpec(
    val cabinets: Int,
    val yearRange: Int,
)

/**
 * 档案房状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property hitRate 命中率 = 柜数/140×0.6 + (200 − 区间)/200×0.4，取 min(1) 后钳到 [0,1]（判据③）。
 * @property missingFile 是否缺卷；柜数×5 < 区间时 missingFile=true，计 missingFile（判据④）。
 */
data class CartulariumState(
    val spec: CartulariumSpec,
    val hitRate: Float,
    val missingFile: Boolean,
)

/** 事件封闭集合：档案侧发动作，钳制、缺卷与幂等校验规则收口在 [ReadingcartulariumHost]。 */
sealed interface ReadingcartulariumEvent {

    /** 设案卷柜数；钳到 [1, 140]，越界计 clamped（判据①）。 */
    data class SetCabinets(val n: Int) : ReadingcartulariumEvent

    /** 设编年区间跨度；钳到 [1, 200]，越界计 clamped（判据②）。 */
    data class SetRange(val y: Int) : ReadingcartulariumEvent

    /** 复位到未设柜数态；累计统计不清零。 */
    data object Reset : ReadingcartulariumEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 缺卷 / 同值幂等 / 被拒 / 非法输入。 */
enum class ReadingcartulariumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 柜数或区间越界被钳回区间。 */
    CLAMPED,

    /** 柜数×5 < 区间，档案房缺卷。 */
    MISSING,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设柜数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / missingFile）/ Empty（未设柜数）/ Failed。 */
enum class ReadingcartulariumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
