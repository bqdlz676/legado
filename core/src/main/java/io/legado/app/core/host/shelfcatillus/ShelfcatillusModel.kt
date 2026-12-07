package io.legado.app.core.host.shelfcatillus

/**
 * 滚轴（catillus）纯数据模型（为什么这样做：把轮径、轴径与折算出的滚动顺滑度 /
 * 是否卡滞收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import）。
 */

/**
 * 滚轴规格（不可变，外部只读）。
 *
 * @property rollerDiaMm 轮径（mm），钳到 [10, 80]，越界计 clamped（判据①）。
 * @property axleMm 轴径（mm），钳到 [2, 20]，越界计 clamped（判据②）。
 */
data class CatillusSpec(
    val rollerDiaMm: Int,
    val axleMm: Int,
)

/**
 * 滚轴状态快照（不可变，外部只读）。
 *
 * @property spec 当前轮径与轴径；未设轮径时为 Empty（判据⑥）。
 * @property smoothness 滚动顺滑度 = min(1, 轮径/80×0.6 + 轴径/20×0.4)，钳到 [0,1]（判据③）。
 * @property jamming 是否卡滞；轴径×6 < 轮径时为 true（判据④）。
 */
data class CatillusState(
    val spec: CatillusSpec,
    val smoothness: Float,
    val jamming: Boolean,
)

/** 事件封闭集合：设轮径 / 设轴径 / 复位；钳制、卡滞与幂等校验规则收口在 [ShelfcatillusHost]。 */
sealed interface CatillusEvent {

    /** 设轮径（mm）；越界钳到 [10, 80]，计 clamped（判据①）。 */
    data class SetDia(val mm: Int) : CatillusEvent

    /** 设轴径（mm）；越界钳到 [2, 20]，计 clamped（判据②）。 */
    data class SetAxle(val mm: Int) : CatillusEvent

    /** 复位到未设轮径态；累计统计不清零。 */
    data object Reset : CatillusEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 卡滞触发 / 同值幂等 / 被拒 / 非法输入。 */
enum class ShelfcatillusMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 轮径或轴径越界被钳回区间。 */
    CLAMPED,

    /** 轴径×6 < 轮径，滚轴卡滞。 */
    JAMMING,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入非法，状态机进 Failed（本包 Int 入口下对称保留，当前事件集不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / jamming）/ Empty（未设轮径）/ Failed。 */
enum class ShelfcatillusStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
