package io.legado.app.core.host.shelfbevel

/**
 * 书架斜边纯数据模型（为什么这样做：把斜边宽与斜角折算成视觉轻量与是否失衡的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 斜边规格（不可变，外部只读）。
 *
 * @property bevelWidthMm 斜边宽（毫米），钳到 [0, 30]（判据①）。
 * @property bevelAngleDeg 斜角（度），钳到 [10, 80]（判据②）。
 */
data class BevelSpec(
    val bevelWidthMm: Float,
    val bevelAngleDeg: Float,
)

/**
 * 斜边状态快照（不可变，外部只读）。
 *
 * @property spec 当前斜边规格；未设斜边时斜边宽恒 0、斜角恒下限 10（判据⑥ Empty 口径）。
 * @property lightness 视觉轻量，按判据③折算并钳到 [0, 1]。
 * @property unbalanced 斜角 < 25 且斜边宽 > 20 判为失衡（判据④）。
 */
data class BevelState(
    val spec: BevelSpec,
    val lightness: Float,
    val unbalanced: Boolean,
)

/** 事件封闭集合：书架斜边发动作，斜边宽 / 斜角规则收口在 [ShelfbevelHost]。 */
sealed interface ShelfbevelEvent {

    /** 设斜边宽（毫米）；越界钳到 [0, 30]，连续同宽同角幂等（判据①⑤）。 */
    data class SetWidth(val w: Float) : ShelfbevelEvent

    /** 设斜角（度）；越界钳到 [10, 80]，连续同角同宽幂等（判据②⑤）。 */
    data class SetAngle(val a: Float) : ShelfbevelEvent

    /** 复位到未设斜边态；累计统计不清零。 */
    data object Reset : ShelfbevelEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 失衡 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfbevelMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 斜边宽或斜角越界被钳回区间。 */
    CLAMPED,

    /** 斜角 < 25 且斜边宽 > 20，判为失衡。 */
    UNBALANCED,

    /** 连续同宽同角，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / unbalanced）/ Empty（未设斜边）/ Failed。 */
enum class ShelfbevelStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
