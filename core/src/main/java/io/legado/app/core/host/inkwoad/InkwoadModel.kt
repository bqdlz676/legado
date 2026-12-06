package io.legado.app.core.host.inkwoad

/**
 * 菘蓝墨纯数据模型（为什么这样做：把发酵天数与石灰比例折算成靛蓝深度与是否发绿的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 菘蓝墨规格（不可变，外部只读）。
 *
 * @property fermentDays 发酵天数，钳到 [1, 30]（判据①）。
 * @property limeRatio 石灰比例，钳到 [0, 0.5]（判据②）。
 */
data class WoadSpec(
    val fermentDays: Int,
    val limeRatio: Float,
)

/**
 * 菘蓝墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设发酵时天数恒取下限、石灰恒取下限（判据⑥ Empty 口径）。
 * @property indigo 靛蓝深度归一值，按判据③折算并钳到 [0, 1]。
 * @property greened 石灰比例 > 0.35f 时判为发绿（判据④）。
 */
data class WoadState(
    val spec: WoadSpec,
    val indigo: Float,
    val greened: Boolean,
)

/** 事件封闭集合：菘蓝墨发动作，天数 / 石灰规则收口在 [InkwoadHost]。 */
sealed interface InkwoadEvent {

    /** 设发酵天数；越界钳到 [1, 30]，连续同天同灰幂等（判据①⑤）。 */
    data class SetDays(val n: Int) : InkwoadEvent

    /** 设石灰比例；越界钳到 [0, 0.5]，连续同灰同天幂等（判据②⑤）。 */
    data class SetLime(val v: Float) : InkwoadEvent

    /** 复位到未设发酵态；累计统计不清零。 */
    data object Reset : InkwoadEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发绿 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkwoadMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 天数或石灰比例越界被钳回区间。 */
    CLAMPED,

    /** 石灰比例 > 0.35f，判为发绿。 */
    GREENED,

    /** 连续同天同灰，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / greened）/ Empty（未设发酵）/ Failed。 */
enum class InkwoadStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
