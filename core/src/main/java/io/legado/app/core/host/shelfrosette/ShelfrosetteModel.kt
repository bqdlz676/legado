package io.legado.app.core.host.shelfrosette

/**
 * 圆花饰纯数据模型（为什么这样做：把花瓣数与中心凸起折算成花饰饱满度与是否失圆的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 圆花饰规格（不可变，外部只读）。
 *
 * @property petalCount 花瓣数，钳到 [4, 24]（判据①）。
 * @property bossHeightMm 中心凸起高度（毫米），钳到 [0, 30]（判据②）。
 */
data class RosetteSpec(
    val petalCount: Int,
    val bossHeightMm: Float,
)

/**
 * 圆花饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前圆花饰规格；未设花瓣时花瓣恒 4、凸起恒 0（判据⑥ Empty 口径）。
 * @property fullness 花饰饱满归一值，钳到 [0, 1]（判据③）。
 * @property offRound 花瓣数为奇数时判失圆（判据④）。
 */
data class RosetteState(
    val spec: RosetteSpec,
    val fullness: Float,
    val offRound: Boolean,
)

/** 事件封闭集合：圆花饰发动作，花饰规则收口在 [ShelfrosetteHost]。 */
sealed interface ShelfrosetteEvent {

    /** 设花瓣数；越界钳到 [4, 24]，连续同瓣同凸幂等（判据①⑤）。 */
    data class SetPetals(val n: Int) : ShelfrosetteEvent

    /** 设中心凸起高度；越界钳到 [0, 30]，连续同凸同瓣幂等（判据②⑤）。 */
    data class SetBoss(val v: Float) : ShelfrosetteEvent

    /** 复位到未设花瓣态；累计统计不清零。 */
    data object Reset : ShelfrosetteEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 失圆 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfrosetteMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 花瓣数或凸起高度越界被钳回。 */
    CLAMPED,

    /** 花瓣数落奇数，花饰判失圆。 */
    OFF_ROUND,

    /** 连续同瓣同凸，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / offRound）/ Empty（未设花瓣）/ Failed。 */
enum class ShelfrosetteStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
