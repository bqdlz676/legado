package io.legado.app.core.host.shelfimpost

/**
 * 拱基纯数据模型（为什么这样做：把拱脚宽度与拱矢高折算成承托力与是否亏卷的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 拱基规格（不可变，外部只读）。
 *
 * @property bearingWidthMm 拱脚宽度（毫米），钳到 [20, 500]（判据①）。
 * @property riseHeightMm 拱矢高（毫米），钳到 [0, 240]（判据②）。
 */
data class ImpostSpec(
    val bearingWidthMm: Float,
    val riseHeightMm: Float,
)

/**
 * 拱基状态快照（不可变，外部只读）。
 *
 * @property spec 当前拱基规格；未设拱脚时宽度恒 20、矢高恒 0（判据⑥ Empty 口径）。
 * @property support 承托力归一值，钳到 [0, 1]（判据③）。
 * @property undercut 拱矢高严格小于 8 毫米时判亏卷（判据④）。
 */
data class ImpostState(
    val spec: ImpostSpec,
    val support: Float,
    val undercut: Boolean,
)

/** 事件封闭集合：拱基发动作，承托规则收口在 [ShelfimpostHost]。 */
sealed interface ShelfimpostEvent {

    /** 设拱脚宽度；越界钳到 [20, 500]，连续同宽同高幂等（判据①⑤）。 */
    data class SetWidth(val v: Float) : ShelfimpostEvent

    /** 设拱矢高；越界钳到 [0, 240]，连续同高同宽幂等（判据②⑤）。 */
    data class SetHeight(val v: Float) : ShelfimpostEvent

    /** 复位到未设拱脚态；累计统计不清零。 */
    data object Reset : ShelfimpostEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 亏卷 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfimpostMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 拱脚宽度或拱矢高越界被钳回。 */
    CLAMPED,

    /** 拱矢高落亏卷闸门以内，拱基判亏卷。 */
    UNDERCUT,

    /** 连续同宽同高，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / undercut）/ Empty（未设拱脚）/ Failed。 */
enum class ShelfimpostStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
