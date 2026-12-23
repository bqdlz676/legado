package io.legado.app.core.host.readingexhedra

/**
 * 外廊坐席（exhedra）纯数据模型（为什么这样做：把座数与廊深折算成静读适宜度与是否喧杂的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有座席 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 外廊坐席规格（不可变，外部只读）。
 *
 * @property seats 座数，钳到 [1, 10]（判据①）。
 * @property depthMm 廊深（毫米），钳到 [900, 4000]（判据②）。
 */
data class ExhedraSpec(
    val seats: Int,
    val depthMm: Int,
)

/**
 * 外廊坐席状态快照（不可变，外部只读）。
 *
 * @property spec 当前坐席规格；未设座数时两分量取区间下限哨兵，不做 null 兜底。
 * @property quiet 静读适宜度归一值，按判据③折算并钳到 [0, 1]。
 * @property noisy 人均廊深不足 200 毫米时判为喧杂（判据④）。
 */
data class ExhedraState(
    val spec: ExhedraSpec,
    val quiet: Float,
    val noisy: Boolean,
)

/** 事件封闭集合：廊席侧发动作，座数 / 廊深规则收口在 [ReadingexhedraHost]。 */
sealed interface ReadingexhedraEvent {

    /** 设座数；越界钳到 [1, 10]，连续同座数同廊深幂等（判据①⑤）。 */
    data class SetSeats(val n: Int) : ReadingexhedraEvent

    /** 设廊深（毫米）；越界钳到 [900, 4000]，连续同参幂等（判据②⑤）。 */
    data class SetDepth(val mm: Int) : ReadingexhedraEvent

    /** 复位到未设座数态；累计统计不清零。 */
    data object Reset : ReadingexhedraEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 喧杂 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingexhedraMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 座数 / 廊深越界被钳回区间。 */
    CLAMPED,

    /** 人均廊深 < 200，判为喧杂。 */
    NOISY,

    /** 连续同座数同廊深，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed。 */
    INVALID,
}

/**
 * 宿主四态：[Ready] 规格齐备无降级；[Degraded] 越界钳制或喧杂；
 * [Empty] 未设座数；[Failed] 输入非法。
 */
enum class ReadingexhedraStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
