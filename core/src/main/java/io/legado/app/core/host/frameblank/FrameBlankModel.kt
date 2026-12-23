package io.legado.app.core.host.frameblank

/**
 * 压印边框空态模型（为什么这样做：把版心为 0、内距非法、线粗为 0 三种空态
 * 收口成不可变文案快照；适用条件：纯 JVM 调度层，不持有画布与平台类型，
 * 本包与其他 host 子包互不 import）。
 *
 * 口径：三种空态各配稳定文案键与一句整数口径建议；其余负向参数进 Failed，
 * 不在空态文案里兜底。
 */

/** 空态种类封闭集合：无空态 / 版心为 0 / 内距非法 / 线粗为 0。 */
enum class BlankKind {
    /** 参数齐备，未落空。 */
    None,

    /** 版心宽或高为 0。 */
    PageZero,

    /** 内距为负。 */
    InsetIllegal,

    /** 框线粗为 0。 */
    StrokeZero,
}

/**
 * 空态结果快照（不可变，外部只读）。
 *
 * @property pageW 版心宽；@property pageH 版心高；@property inset 框内距；@property stroke 框线粗。
 * @property kind 命中的空态种类；@property copyKey 文案键；@property hint 一句建议。
 */
data class BlankResult(
    val pageW: Int,
    val pageH: Int,
    val inset: Int,
    val stroke: Int,
    val kind: BlankKind,
    val copyKey: String,
    val hint: String,
)

/** 事件封闭集合：携入版心、内距与线粗 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface FrameBlankEvent {

    /** 携入版心宽 pageW、版心高 pageH、内距 inset 与线粗 stroke；nowMs 仅打点不参与判定。 */
    data class SetBlank(val pageW: Int, val pageH: Int, val inset: Int, val stroke: Int, val nowMs: Long) : FrameBlankEvent

    /** 复位到无规格态；累计统计不清零。 */
    data object Reset : FrameBlankEvent
}

/** 本包内收口标记：常规 / 命中空态 / 空态拒入 / 幂等 / 非法输入 / 复位。 */
enum class FrameBlankMark {

    /** 参数齐备，常规接受。 */
    PLAIN,

    /** 命中三种空态之一。 */
    BLANK,

    /** Failed 或空态下被挡回的动作。 */
    REJECTED,

    /** 连续相同规格，状态未改。 */
    IDEMPOTENT,

    /** 非法整数输入进 Failed。 */
    INVALID,

    /** 复位事件。 */
    RESET,
}

/** 宿主四态：Ready（齐备）/ Degraded（预留）/ Empty（命中空态）/ Failed（非法输入）。 */
enum class FrameBlankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
