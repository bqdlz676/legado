package io.legado.app.core.host.shelfpluteus

/**
 * 托板（pluteus）纯数据模型（为什么这样做：把板长、托架数与折算出的刚度 / 是否下弯收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 托板规格（不可变，外部只读）。
 *
 * @property shelfMm 板长（毫米），钳到 [200, 1600]，越界计 clamped（判据①）。
 * @property brackets 托架数，钳到 [2, 8]，越界计 clamped（判据②）。
 */
data class PluteusSpec(
    val shelfMm: Int,
    val brackets: Int,
)

/**
 * 托板状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property rigidity 刚度 = (1600−板长)/1400×0.6 + 托架/8×0.4，取 min(1) 后钳到 [0,1]（判据③）。
 * @property sagging 是否下弯；板长 > 1200 时 sagging=true，计 sagging（判据④）。
 */
data class PluteusState(
    val spec: PluteusSpec,
    val rigidity: Float,
    val sagging: Boolean,
)

/** 事件封闭集合：托板侧发动作，钳制、下弯与幂等校验规则收口在 [ShelfpluteusHost]。 */
sealed interface PluteusEvent {

    /** 设板长（毫米）；钳到 [200, 1600]，越界计 clamped（判据①）。 */
    data class SetShelf(val mm: Int) : PluteusEvent

    /** 设托架数；钳到 [2, 8]，越界计 clamped（判据②）。 */
    data class SetBrackets(val n: Int) : PluteusEvent

    /** 复位到未设板长态；累计统计不清零。 */
    data object Reset : PluteusEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 下弯 / 同值幂等 / 被拒 / 非法输入。 */
enum class PluteusMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 板长或托架数越界被钳回区间。 */
    CLAMPED,

    /** 板长 > 1200，托板下弯。 */
    SAGGING,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设板长 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入落 Failed（Int-only 包，当前不可达，契约预留）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / sagging）/ Empty（未设板长）/ Failed。 */
enum class PluteusStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
