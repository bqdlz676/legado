package io.legado.app.core.host.inkindigo

/**
 * 靛青墨纯数据模型（为什么这样做：把蓝草发酵度与石灰比例折算成靛色纯度与是否发灰的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 靛青规格（不可变，外部只读）。
 *
 * @property fermentRatio 蓝草发酵度，钳到 [0, 1]（判据①）。
 * @property limeRatio 石灰比例，钳到 [0, 1]（判据②）。
 */
data class IndigoSpec(
    val fermentRatio: Float,
    val limeRatio: Float,
)

/**
 * 靛青状态快照（不可变，外部只读）。
 *
 * @property spec 当前靛青规格；未设发酵时发酵度恒 0、石灰恒 0（判据⑥ Empty 口径）。
 * @property purity 靛色纯度归一值，钳到 [0, 1]（判据③）。
 * @property greyish 石灰比例严格大于 0.8 时判为发灰（判据④）。
 */
data class IndigoState(
    val spec: IndigoSpec,
    val purity: Float,
    val greyish: Boolean,
)

/** 事件封闭集合：靛青墨发动作，纯度规则收口在 [InkindigoHost]。 */
sealed interface InkindigoEvent {

    /** 设发酵度；越界钳到 [0, 1]，连续同发酵同石灰幂等（判据①⑤）。 */
    data class SetFerment(val f: Float) : InkindigoEvent

    /** 设石灰比例；越界钳到 [0, 1]，连续同石灰同发酵幂等（判据②⑤）。 */
    data class SetLime(val l: Float) : InkindigoEvent

    /** 复位到未设发酵态；累计统计不清零。 */
    data object Reset : InkindigoEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发灰 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkindigoMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 发酵度或石灰比例越界被钳回。 */
    CLAMPED,

    /** 石灰过量，墨色判发灰。 */
    GREYISH,

    /** 连续同发酵同石灰，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / greyish）/ Empty（未设发酵）/ Failed。 */
enum class InkindigoStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
