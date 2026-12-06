package io.legado.app.core.host.shelfledgebeam

/**
 * 书架搁梁纯数据模型（为什么这样做：把梁厚与跨距归一后的挠度指数、加撑判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 搁梁规格（不可变，外部只读）。
 *
 * @property beamDepthMm 梁厚 mm，钳到 [12, 60]（判据①）。
 * @property spanMm 跨距 mm，钳到 [300, 1800]（判据②）。
 */
data class LedgeBeamSpec(
    val beamDepthMm: Float,
    val spanMm: Float,
)

/**
 * 搁梁状态快照（不可变，外部只读）。
 *
 * @property spec 当前搁梁规格；未设梁厚时梁厚取下限、跨距取下限（判据⑥ Empty）。
 * @property deflection 挠度指数归一值，钳到 [0, 1]（判据③）。
 * @property needsProp 是否需加撑；挠度 > 0.5 为 true（判据④）。
 */
data class LedgeBeamState(
    val spec: LedgeBeamSpec,
    val deflection: Float,
    val needsProp: Boolean,
)

/** 事件封闭集合：排版侧发动作，搁梁规则收口在 [ShelfledgebeamHost]。 */
sealed interface ShelfledgebeamEvent {

    /** 设梁厚；越界钳到 [12, 60]，同厚同跨幂等（判据①⑤）。 */
    data class SetDepth(val d: Float) : ShelfledgebeamEvent

    /** 设跨距；越界钳到 [300, 1800]，同厚同跨幂等（判据②⑤）。 */
    data class SetSpan(val s: Float) : ShelfledgebeamEvent

    /** 复位到无梁厚态；累计统计不清零。 */
    data object Reset : ShelfledgebeamEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 需加撑 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class ShelfledgebeamMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 梁厚或跨距越界被钳回。 */
    CLAMPED,

    /** 挠度超阈值，需加装撑杆。 */
    NEEDS_PROP,

    /** 连续同厚同跨，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / needsProp）/ Empty（未设梁厚）/ Failed。 */
enum class ShelfledgebeamStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
