package io.legado.app.core.host.shelfproscaenium

/**
 * 台口（proscaenium）纯数据模型（为什么这样做：把台口宽与进深折算成观演视野与是否过扁的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有构件 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 台口规格（不可变，外部只读）。
 *
 * @property stageWidthMm 台口宽（毫米），钳到 [1200, 12000]（判据①）。
 * @property depthMm 台口进深（毫米），钳到 [400, 9000]（判据②）。
 */
data class ProscaeniumSpec(
    val stageWidthMm: Int,
    val depthMm: Int,
)

/**
 * 台口状态快照（不可变，外部只读）。
 *
 * @property spec 当前台口规格；未设台口时宽 / 进深均取区间下限哨兵，不做 null 兜底。
 * @property sight 观演视野归一值，按判据③折算并钳到 [0, 1]。
 * @property flat 面宽进深比严格大于 3.2 时判为过扁（判据④）。
 */
data class ProscaeniumState(
    val spec: ProscaeniumSpec,
    val sight: Float,
    val flat: Boolean,
)

/** 事件封闭集合：台口侧发动作，宽 / 进深规则收口在 [ShelfproscaeniumHost]。 */
sealed interface ShelfproscaeniumEvent {

    /** 设台口宽（毫米）；越界钳到 [1200, 12000]，连续同宽同进深幂等（判据①⑤）。 */
    data class SetWidth(val mm: Int) : ShelfproscaeniumEvent

    /** 设台口进深（毫米）；越界钳到 [400, 9000]，连续同进深同宽幂等（判据②⑤）。 */
    data class SetDepth(val mm: Int) : ShelfproscaeniumEvent

    /** 复位到未设台口态；累计统计不清零。 */
    data object Reset : ShelfproscaeniumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 过扁 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfproscaeniumMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 台口宽或进深越界被钳回区间。 */
    CLAMPED,

    /** 面宽进深比 > 3.2，判为过扁。 */
    FLAT,

    /** 连续同宽同进深，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed。 */
    INVALID,
}

/**
 * 宿主四态：[Ready] 规格齐备无降级；[Degraded] 越界钳制或过扁；
 * [Empty] 未设台口；[Failed] 输入非法。
 */
enum class ShelfproscaeniumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
