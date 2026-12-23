package io.legado.app.core.host.shelfgorge2

/**
 * 凹槽刻痕纯数据模型（为什么这样做：把槽宽、槽深与折算出的刻痕感 / 是否过浅收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 凹槽规格（不可变，外部只读）。
 *
 * @property grooveMm 槽宽 mm，钳到 [3, 40]，越界计 clamped（判据①）。
 * @property depthMm 槽深 mm，钳到 [2, 30]，越界计 clamped（判据②）。
 */
data class Gorge2Spec(
    val grooveMm: Int,
    val depthMm: Int,
)

/**
 * 凹槽状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property incision 刻痕感 = 槽宽/40×0.5 + 槽深/30×0.5，取 min(1) 后钳到 [0,1]（判据③）。
 * @property shallow 是否过浅；槽深严格小于 8mm 时 shallow=true，计 shallow（判据④）。
 */
data class Gorge2State(
    val spec: Gorge2Spec,
    val incision: Float,
    val shallow: Boolean,
)

/** 事件封闭集合：凹槽侧发动作，钳制、过浅与幂等校验规则收口在 [ShelfGorge2Host]。 */
sealed interface Shelfgorge2Event {

    /** 设槽宽 mm；钳到 [3, 40]，越界计 clamped（判据①）。 */
    data class SetGroove(val mm: Int) : Shelfgorge2Event

    /** 设槽深 mm；钳到 [2, 30]，未设槽宽前被拒（判据②⑥）。 */
    data class SetDepth(val mm: Int) : Shelfgorge2Event

    /** 复位到未设槽宽态；累计统计不清零。 */
    data object Reset : Shelfgorge2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 过浅 / 同值幂等 / 被拒 / 非法输入。 */
enum class Shelfgorge2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 槽宽或槽深越界被钳回区间。 */
    CLAMPED,

    /** 槽深 < 8mm，刻痕过浅。 */
    SHALLOW,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设槽宽 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包 Int 入参，契约保留不可达分支）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / shallow）/ Empty（未设槽宽）/ Failed。 */
enum class Shelfgorge2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
