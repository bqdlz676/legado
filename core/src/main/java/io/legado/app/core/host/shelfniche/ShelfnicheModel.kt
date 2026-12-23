package io.legado.app.core.host.shelfniche

/**
 * 书架壁龛位纯数据模型（为什么这样做：把龛深与龛宽折算成陈列余裕与是否塞满的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有书架 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 壁龛规格（不可变，外部只读）。
 *
 * @property nicheDepthMm 龛深（毫米），钳到 [100, 500]（判据①）。
 * @property nicheWidthMm 龛宽（毫米），钳到 [100, 800]（判据②）。
 */
data class NicheSpec(
    val nicheDepthMm: Float,
    val nicheWidthMm: Float,
)

/**
 * 壁龛状态快照（不可变，外部只读）。
 *
 * @property spec 当前壁龛规格；未设龛深时龛深恒下限 100、龛宽恒下限 100（判据⑥ Empty 口径）。
 * @property margin 陈列余裕度，按判据③折算并钳到 [0, 1]。
 * @property jammed 余裕度 < 0.2 判为塞满（判据④）。
 */
data class NicheState(
    val spec: NicheSpec,
    val margin: Float,
    val jammed: Boolean,
)

/** 事件封闭集合：壁龛发动作，龛深 / 龛宽规则收口在 [ShelfnicheHost]。 */
sealed interface ShelfnicheEvent {

    /** 设龛深（毫米）；越界钳到 [100, 500]，连续同深同宽幂等（判据①⑤）。 */
    data class SetDepth(val d: Float) : ShelfnicheEvent

    /** 设龛宽（毫米）；越界钳到 [100, 800]，连续同宽同深幂等（判据②⑤）。 */
    data class SetWidth(val w: Float) : ShelfnicheEvent

    /** 复位到未设龛深态；累计统计不清零。 */
    data object Reset : ShelfnicheEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 塞满 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfnicheMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 龛深或龛宽越界被钳回区间。 */
    CLAMPED,

    /** 余裕度 < 0.2，判为塞满。 */
    JAMMED,

    /** 连续同深同宽，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / jammed）/ Empty（未设龛深）/ Failed。 */
enum class ShelfnicheStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
