package io.legado.app.core.host.readinglibrarium3

/**
 * 书斋（librarium）纯数据模型（为什么这样做：把书柜数、案面宽与折算出的研读感 / 是否拥挤
 * 收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 书斋规格（不可变，外部只读）。
 *
 * @property cases 书柜数，钳到 [2, 12]，越界计 clamped（判据①）。
 * @property tableMm 案面宽（毫米），钳到 [700, 2600]，越界计 clamped（判据②）。
 */
data class Librarium3Spec(
    val cases: Int,
    val tableMm: Int,
)

/**
 * 书斋状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property study 研读感 = 书柜/12×0.4 + 案面宽/2600×0.6，取 min(1) 后钳到 [0,1]（判据③）。
 * @property crammed 是否拥挤；案面宽严格小于 1000 毫米时 crammed=true，计 crammed（判据④）。
 */
data class Librarium3State(
    val spec: Librarium3Spec,
    val study: Float,
    val crammed: Boolean,
)

/** 事件封闭集合：书斋侧发动作，钳制、拥挤与幂等校验规则收口在 [ReadingLibrarium3Host]。 */
sealed interface Readinglibrarium3Event {

    /** 设书柜数；钳到 [2, 12]，越界计 clamped（判据①）。 */
    data class SetCases(val n: Int) : Readinglibrarium3Event

    /** 设案面宽（毫米）；钳到 [700, 2600]，越界计 clamped（判据②）。 */
    data class SetTable(val mm: Int) : Readinglibrarium3Event

    /** 复位到未设书柜态；累计统计不清零。 */
    data object Reset : Readinglibrarium3Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 拥挤 / 同值幂等 / 被拒 / 非法输入。 */
enum class Readinglibrarium3Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 书柜数或案面宽越界被钳回区间。 */
    CLAMPED,

    /** 案面宽 < 1000 毫米，书斋拥挤。 */
    CRAMMED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设书柜 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参为 Int，此分支不可达，仅为契约对称保留）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / crammed）/ Empty（未设书柜）/ Failed。 */
enum class Readinglibrarium3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
