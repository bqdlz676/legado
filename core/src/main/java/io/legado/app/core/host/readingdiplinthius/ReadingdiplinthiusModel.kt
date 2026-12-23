package io.legado.app.core.host.readingdiplinthius

/**
 * 双砖道（diplinthius）纯数据模型（为什么这样做：把排数、过道宽与折算出的人流顺畅度 / 是否拥挤
 * 收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 双砖道规格（不可变，外部只读）。
 *
 * @property rows 排数，钳到 [1, 10]，越界计 clamped（判据①）。
 * @property aisleMm 过道宽（毫米），钳到 [500, 2400]，越界计 clamped（判据②）。
 */
data class DiplinthiusSpec(
    val rows: Int,
    val aisleMm: Int,
)

/**
 * 双砖道状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property flow 人流顺畅度 = 过道/2400×0.7 + (10−排数)/9×0.3，取 min(1) 后钳到 [0,1]（判据③）。
 * @property jostling 是否拥挤；过道宽 < 800 时 jostling=true，计 jostling（判据④）。
 */
data class DiplinthiusState(
    val spec: DiplinthiusSpec,
    val flow: Float,
    val jostling: Boolean,
)

/** 事件封闭集合：砖道侧发动作，钳制、拥挤与幂等校验规则收口在 [ReadingdiplinthiusHost]。 */
sealed interface ReadingdiplinthiusEvent {

    /** 设排数；钳到 [1, 10]，越界计 clamped（判据①）。 */
    data class SetRows(val n: Int) : ReadingdiplinthiusEvent

    /** 设过道宽（毫米）；钳到 [500, 2400]，越界计 clamped（判据②）。 */
    data class SetAisle(val mm: Int) : ReadingdiplinthiusEvent

    /** 复位到未设排数态；累计统计不清零。 */
    data object Reset : ReadingdiplinthiusEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 拥挤 / 同值幂等 / 被拒 / 非法输入。 */
enum class ReadingdiplinthiusMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 排数或过道宽越界被钳回区间。 */
    CLAMPED,

    /** 过道宽 < 800，砖道拥挤。 */
    JOSTLING,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设排数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入落 Failed（Int-only 包，当前不可达，契约预留）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / jostling）/ Empty（未设排数）/ Failed。 */
enum class ReadingdiplinthiusStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
