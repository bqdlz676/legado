package io.legado.app.core.host.bleedhalo

/**
 * 渗化光晕纯数据模型（为什么这样做：渗化半径与笔画宽折算光晕外径、邻行覆盖判定与建议下墨量的
 * 不可变快照；适用条件：纯 JVM 调度层，只收整数，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 光晕输入规格（不可变，外部只读）。
 *
 * @property radius 渗化半径，口径区间 [0, 200]（判据①）。
 * @property stroke 笔画宽，口径区间 [1, 100]（判据②）。
 * @property lineSpacing 给定行距，口径区间 [1, 2000]（判据③）。
 */
data class HaloSpec(
    val radius: Int,
    val stroke: Int,
    val lineSpacing: Int,
)

/**
 * 光晕结果快照（不可变，外部只读）。
 *
 * @property spec 当前输入规格；未设半径时半径恒 0、笔画宽恒 1、行距恒 1（判据⑥ Empty 口径）。
 * @property outerDiameter 光晕外径 = 笔画宽 + 3 × 半径（判据④）。
 * @property halfExtent 光晕半幅 = 外径 / 2（整数下取整，判据⑤）。
 * @property coversLine 半幅 ≥ 行距即盖邻行（判据⑤）。
 * @property suggestedInk 建议下墨量：盖邻行则减墨，否则加墨，钳到 [0, 1000]（判据⑥）。
 */
data class HaloState(
    val spec: HaloSpec,
    val outerDiameter: Int,
    val halfExtent: Int,
    val coversLine: Boolean,
    val suggestedInk: Int,
)

/** 事件封闭集合：光晕发动作，半径 / 笔画宽 / 行距折算规则收口在 [BleedhaloHost]。 */
sealed interface HaloEvent {

    /** 设渗化半径；越界钳到 [0, 200]，连续同参幂等（判据①⑤）。 */
    data class SetRadius(val radius: Int) : HaloEvent

    /** 设笔画宽；越界钳到 [1, 100]，连续同参幂等（判据②⑤）。 */
    data class SetStroke(val stroke: Int) : HaloEvent

    /** 设行距；越界钳到 [1, 2000]，连续同参幂等（判据③⑤）。 */
    data class SetLineSpacing(val lineSpacing: Int) : HaloEvent

    /** 主动置坏：上游给出无法收口的输入，进 Failed 态。 */
    data class Invalidate(val reason: String) : HaloEvent

    /** 复位到未设半径态；累计统计不清零。 */
    data object Reset : HaloEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 盖邻行 / 同参幂等 / 空态拒入 / 置坏进 Failed。 */
enum class HaloMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 半径 / 笔画宽 / 行距越界被钳回区间。 */
    CLAMPED,

    /** 光晕半幅盖过邻行。 */
    COVERS,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 主动置坏进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / covers）/ Empty（未设半径）/ Failed。 */
enum class HaloStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
