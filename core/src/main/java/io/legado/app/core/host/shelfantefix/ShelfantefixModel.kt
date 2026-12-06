package io.legado.app.core.host.shelfantefix

/**
 * 书架瓦檐尖饰纯数据模型（为什么这样做：把尖饰数与仰角折算成天际韵律与是否断脊的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 瓦檐尖饰规格（不可变，外部只读）。
 *
 * @property finialCount 尖饰数，钳到 [1, 24]（判据①）。
 * @property tiltDeg 仰角（度），钳到 [0, 60]（判据②）。
 */
data class AntefixSpec(
    val finialCount: Int,
    val tiltDeg: Float,
)

/**
 * 瓦檐尖饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设尖饰时尖饰数恒 1、仰角恒 0（判据⑥ Empty 口径）。
 * @property skyline 天际韵律归一值，按判据③折算并钳到 [0, 1]。
 * @property ridgeBroken 仰角严格大于 45° 时判为断脊（判据④）。
 */
data class AntefixState(
    val spec: AntefixSpec,
    val skyline: Float,
    val ridgeBroken: Boolean,
)

/** 事件封闭集合：瓦檐尖饰发动作，尖饰数 / 仰角规则收口在 [ShelfantefixHost]。 */
sealed interface ShelfantefixEvent {

    /** 设尖饰数；越界钳到 [1, 24]，连续同尖饰同仰角幂等（判据①⑤）。 */
    data class SetFinials(val n: Int) : ShelfantefixEvent

    /** 设仰角（度）；越界钳到 [0, 60]，连续同仰角同尖饰幂等（判据②⑤）。 */
    data class SetTilt(val a: Float) : ShelfantefixEvent

    /** 复位到未设尖饰态；累计统计不清零。 */
    data object Reset : ShelfantefixEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 断脊 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfantefixMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 尖饰数或仰角越界被钳回区间。 */
    CLAMPED,

    /** 仰角 > 45°，判为断脊。 */
    RIDGE_BROKEN,

    /** 连续同尖饰同仰角，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / ridgeBroken）/ Empty（未设尖饰）/ Failed。 */
enum class ShelfantefixStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
