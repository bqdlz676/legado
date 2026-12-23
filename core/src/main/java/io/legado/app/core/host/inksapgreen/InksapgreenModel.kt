package io.legado.app.core.host.inksapgreen

/**
 * 树汁绿墨纯数据模型（为什么这样做：把鼠李汁浓度与明矾比例折算成绿意与是否褪色的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 树汁绿墨规格（不可变，外部只读）。
 *
 * @property juiceRatio 鼠李汁浓度比，钳到 [0, 1]（判据①）。
 * @property alumRatio 明矾比例，钳到 [0, 0.5]（判据②）。
 */
data class SapgreenSpec(
    val juiceRatio: Float,
    val alumRatio: Float,
)

/**
 * 树汁绿墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设树汁时树汁比恒下限 0、明矾比恒下限 0（判据⑥ Empty 口径）。
 * @property verdancy 绿意归一值，按判据③折算并钳到 [0, 1]。
 * @property faded 明矾比 < 0.1 时判为褪色（判据④）。
 */
data class SapgreenState(
    val spec: SapgreenSpec,
    val verdancy: Float,
    val faded: Boolean,
)

/** 事件封闭集合：树汁绿墨发动作，树汁 / 明矾规则收口在 [InksapgreenHost]。 */
sealed interface InksapgreenEvent {

    /** 设鼠李汁浓度比；越界钳到 [0, 1]，连续同汁同矾幂等（判据①⑤）。 */
    data class SetJuice(val v: Float) : InksapgreenEvent

    /** 设明矾比例；越界钳到 [0, 0.5]，连续同矾同汁幂等（判据②⑤）。 */
    data class SetAlum(val v: Float) : InksapgreenEvent

    /** 复位到未设树汁态；累计统计不清零。 */
    data object Reset : InksapgreenEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 褪色 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InksapgreenMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 树汁比或明矾比越界被钳回区间。 */
    CLAMPED,

    /** 明矾比 < 0.1，判为褪色。 */
    FADED,

    /** 连续同汁同矾，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / faded）/ Empty（未设树汁）/ Failed。 */
enum class InksapgreenStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
