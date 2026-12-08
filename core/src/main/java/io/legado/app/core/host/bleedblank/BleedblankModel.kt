package io.legado.app.core.host.bleedblank

/**
 * 渗化空态纯数据模型（为什么这样做：把墨量为 0、吸水性非法、半径为 0 三种空态收口成
 * 文案键与处置建议的不可变快照；适用条件：纯 JVM 调度层，只收整数，不持有平台类型，
 * 本包与其他 host 子包互不 import）。
 */

/**
 * 空态判定输入（不可变，外部只读）。
 *
 * @property ink 墨量，口径区间 [0, 1000]（判据①）。
 * @property absorbency 纸吸水性，口径区间 [0, 1000]，越界即非法（判据②）。
 * @property radius 渗化半径，小于等于 0 视为无渗化（判据③）。
 */
data class BlankInput(
    val ink: Int,
    val absorbency: Int,
    val radius: Int,
)

/** 空态类别封闭集合：墨量为零 / 吸水性非法 / 半径为零 / 非空态。 */
enum class BlankKind {
    /** 墨量为 0。 */
    InkZero,

    /** 吸水性越界非法。 */
    AbsorbencyIllegal,

    /** 半径为 0（或负）。 */
    RadiusZero,

    /** 非空态，落墨正常。 */
    Normal,
}

/**
 * 空态判定结果（不可变，外部只读）。
 *
 * @property kind 命中的空态类别（判据④）。
 * @property key 文案键，供壳层取展示文案（判据④）。
 * @property suggestion 对应处置建议（判据④）。
 */
data class BlankOutcome(
    val kind: BlankKind,
    val key: String,
    val suggestion: String,
)

/** 事件封闭集合：空态判定动作收口在 [BleedblankHost]。 */
sealed interface BlankEvent {

    /** 按墨量、吸水性、半径判定一次空态。 */
    data class Classify(val ink: Int, val absorbency: Int, val radius: Int) : BlankEvent

    /** 主动置坏：上游给出无法收口的输入，进 Failed 态。 */
    data class Invalidate(val reason: String) : BlankEvent

    /** 复位到未判定态；累计统计不清零。 */
    data object Reset : BlankEvent
}

/** 本包内收口标记：常规接受 / 空态命中 / 非法吸水性 / 空态拒入 / 置坏进 Failed。 */
enum class BlankMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 命中墨量为零或半径为零的空态。 */
    EMPTY,

    /** 吸水性越界，判为非法。 */
    ILLEGAL,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 主动置坏进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready（非空态）/ Degraded（非法吸水性）/ Empty（未判定或命中空态）/ Failed。 */
enum class BlankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
