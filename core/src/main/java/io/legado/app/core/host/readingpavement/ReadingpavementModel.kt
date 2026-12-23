package io.legado.app.core.host.readingpavement

/**
 * 阅读铺地纯数据模型（为什么这样做：把地砖缝宽与材质摩擦折算成行走安稳度与是否打滑的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 铺地规格（不可变，外部只读）。
 *
 * @property jointWidthMm 地砖缝宽（毫米），钳到 [0, 20]（判据①）。
 * @property frictionCoef 材质摩擦系数，钳到 [0.1, 1]（判据②）。
 */
data class PavementSpec(
    val jointWidthMm: Float,
    val frictionCoef: Float,
)

/**
 * 铺地状态快照（不可变，外部只读）。
 *
 * @property spec 当前铺地规格；未设缝宽时缝宽恒 0、摩擦恒 0（判据⑥ Empty 口径）。
 * @property steadiness 行走安稳度，钳到 [0, 1]（判据③）。
 * @property slippery 摩擦系数 < 0.35 判为打滑（判据④）。
 */
data class PavementState(
    val spec: PavementSpec,
    val steadiness: Float,
    val slippery: Boolean,
)

/** 事件封闭集合：铺地发动作，缝宽 / 摩擦规则收口在 [ReadingpavementHost]。 */
sealed interface ReadingpavementEvent {

    /** 设地砖缝宽；越界钳到 [0, 20]，连续同缝同摩幂等（判据①⑤）。 */
    data class SetJoint(val w: Float) : ReadingpavementEvent

    /** 设摩擦系数；越界钳到 [0.1, 1]，连续同摩同缝幂等（判据②⑤）。 */
    data class SetFriction(val f: Float) : ReadingpavementEvent

    /** 复位到未设缝宽态；累计统计不清零。 */
    data object Reset : ReadingpavementEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 打滑 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingpavementMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 缝宽或摩擦越界被钳回区间。 */
    CLAMPED,

    /** 摩擦系数 < 0.35，判为打滑。 */
    SLIPPERY,

    /** 连续同缝宽同摩擦，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / slippery）/ Empty（未设缝宽）/ Failed。 */
enum class ReadingpavementStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
