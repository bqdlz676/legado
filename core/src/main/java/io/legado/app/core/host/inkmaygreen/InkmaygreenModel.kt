package io.legado.app.core.host.inkmaygreen

/**
 * 五月绿墨纯数据模型（为什么这样做：把键树皮汁与熟石灰比例折算成青翠度与是否泛白的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 五月绿墨规格（不可变，外部只读）。
 *
 * @property buckthornRatio 键树皮汁比例，钳到 [0, 1]（判据①）。
 * @property limeRatio 熟石灰比例，钳到 [0, 1]（判据②）。
 */
data class MaygreenSpec(
    val buckthornRatio: Float,
    val limeRatio: Float,
)

/**
 * 五月绿墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨色规格；未设键树汁时两比例恒 0（判据⑥ Empty 口径）。
 * @property verdancy 青翠度归一值，钳到 [0, 1]（判据③）。
 * @property chalky 熟石灰比例严格大于 0.5 判为泛白（判据④）。
 */
data class MaygreenState(
    val spec: MaygreenSpec,
    val verdancy: Float,
    val chalky: Boolean,
)

/** 事件封闭集合：五月绿墨发动作，配色规则收口在 [InkmaygreenHost]。 */
sealed interface InkmaygreenEvent {

    /** 设键树皮汁比例；越界钳到 [0, 1]，连续同比例同石灰幂等（判据①⑤）。 */
    data class SetBuckthorn(val ratio: Float) : InkmaygreenEvent

    /** 报熟石灰比例；越界钳到 [0, 1]，连续同石灰同键树汁幂等（判据②⑤）。 */
    data class SetLime(val ratio: Float) : InkmaygreenEvent

    /** 复位到未设键树汁态；累计统计不清零。 */
    data object Reset : InkmaygreenEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 泛白 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkmaygreenMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 键树汁或石灰比例越界被钳回。 */
    CLAMPED,

    /** 石灰过多，墨色判泛白。 */
    CHALKY,

    /** 连续同键树汁同石灰比例，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / chalky）/ Empty（未设键树汁）/ Failed。 */
enum class InkmaygreenStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
