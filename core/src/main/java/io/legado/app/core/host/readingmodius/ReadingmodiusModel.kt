package io.legado.app.core.host.readingmodius

/**
 * 量斗（modius）纯数据模型（为什么这样做：把斗数、斗宽与折算出的充盈度 /
 * 是否溢出收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 量斗规格（不可变，外部只读）。
 *
 * @property scoops 斗数，钳到 [0, 12]，越界计 clamped（判据①）。
 * @property binMm 斗宽（毫米），钳到 [200, 1600]，越界计 clamped（判据②）。
 */
data class ModiusSpec(
    val scoops: Int,
    val binMm: Int,
)

/**
 * 量斗状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property fullness 充盈度 = 斗数/12×0.6 + 斗宽/1600×0.4，取 min(1) 后钳到 [0,1]（判据③）。
 * @property spilling 是否溢出；充盈度 > 0.9 时 spilling=true，计 spilling（判据④）。
 */
data class ModiusState(
    val spec: ModiusSpec,
    val fullness: Float,
    val spilling: Boolean,
)

/** 事件封闭集合：量斗侧发动作，钳制、溢出与幂等校验规则收口在 [ReadingmodiusHost]。 */
sealed interface ReadingmodiusEvent {

    /** 设斗数；钳到 [0, 12]，越界计 clamped（判据①）。 */
    data class SetScoops(val n: Int) : ReadingmodiusEvent

    /** 设斗宽（毫米）；钳到 [200, 1600]，越界计 clamped（判据②）。 */
    data class SetBin(val mm: Int) : ReadingmodiusEvent

    /** 复位到未设斗数态；累计统计不清零。 */
    data object Reset : ReadingmodiusEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 溢出 / 同值幂等 / 被拒 / 非法输入。 */
enum class ReadingmodiusMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 斗数或斗宽越界被钳回区间。 */
    CLAMPED,

    /** 充盈度 > 0.9，量斗过满溢出。 */
    SPILLING,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设斗数 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参为 Int，枚举留口不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / spilling）/ Empty（未设斗数）/ Failed。 */
enum class ReadingmodiusStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
