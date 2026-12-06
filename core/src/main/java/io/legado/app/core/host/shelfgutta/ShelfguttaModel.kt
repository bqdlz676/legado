package io.legado.app.core.host.shelfgutta

/**
 * 檐口滴水纯数据模型（为什么这样做：把滴水间距与槽深折算成排水效率与是否溢出的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有构件 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 滴水规格（不可变，外部只读）。
 *
 * @property dropSpacingMm 滴水间距（毫米），钳到 [4, 80]（判据①）。
 * @property channelDepthMm 槽深（毫米），钳到 [2, 30]（判据②）。
 */
data class GuttaSpec(
    val dropSpacingMm: Float,
    val channelDepthMm: Float,
)

/**
 * 滴水状态快照（不可变，外部只读）。
 *
 * @property spec 当前滴水规格；未设间距时间距恒 4mm、槽深恒 2mm（判据⑥ Empty 口径）。
 * @property drainage 排水效率归一值，按判据③折算并钳到 [0, 1]。
 * @property overflowing 槽深严格小于 5mm 时判为溢出（判据④）。
 */
data class GuttaState(
    val spec: GuttaSpec,
    val drainage: Float,
    val overflowing: Boolean,
)

/** 事件封闭集合：檐口侧发动作，间距 / 槽深规则收口在 [ShelfguttaHost]。 */
sealed interface ShelfguttaEvent {

    /** 设滴水间距（毫米）；越界钳到 [4, 80]，连续同间距同槽深幂等（判据①⑤）。 */
    data class SetSpacing(val v: Float) : ShelfguttaEvent

    /** 设槽深（毫米）；越界钳到 [2, 30]，连续同槽深同间距幂等（判据②⑤）。 */
    data class SetDepth(val v: Float) : ShelfguttaEvent

    /** 复位到未设间距态；累计统计不清零。 */
    data object Reset : ShelfguttaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 溢出 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfguttaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 间距或槽深越界被钳回区间。 */
    CLAMPED,

    /** 槽深 < 5mm，判为溢出。 */
    OVERFLOWING,

    /** 连续同间距同槽深，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / overflowing）/ Empty（未设间距）/ Failed。 */
enum class ShelfguttaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
