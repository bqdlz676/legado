package io.legado.app.core.host.readingnarthex

/**
 * 阅读前廊纯数据模型（为什么这样做：把廊柱数与门洞宽折算的入内缓冲、穿堂风判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import）。
 */

/**
 * 阅读前廊规格（不可变，外部只读）。
 *
 * @property columnCount 廊柱数，钳到 [2, 24]，越界计 clamped（判据①）。
 * @property portalWidthMm 门洞宽（毫米），钳到 [800, 4000]，越界计 clamped（判据②）。
 */
data class NarthexSpec(
    val columnCount: Int,
    val portalWidthMm: Float,
)

/**
 * 阅读前廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前廊柱数与门洞宽；未设廊柱时廊柱取下限、门洞宽取下限（判据⑥ Empty）。
 * @property buffer 入内缓冲归一值，钳到 [0, 1]（判据③）。
 * @property draughty 是否穿堂；门洞宽 > 3000mm 且廊柱 < 6 为 true（判据④）。
 */
data class NarthexState(
    val spec: NarthexSpec,
    val buffer: Float,
    val draughty: Boolean,
)

/** 事件封闭集合：排版侧发动作，廊柱数 / 门洞宽钳制与穿堂风判定收口在 [ReadingnarthexHost]。 */
sealed interface ReadingnarthexEvent {

    /** 设廊柱数；钳到 [2, 24]，同柱同门幂等（判据①⑤）。 */
    data class SetColumns(val n: Int) : ReadingnarthexEvent

    /** 设门洞宽（毫米）；钳到 [800, 4000]，同柱同门幂等（判据②⑤）。 */
    data class SetPortal(val w: Float) : ReadingnarthexEvent

    /** 复位到未设廊柱态；累计统计不清零。 */
    data object Reset : ReadingnarthexEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 穿堂 / 同参幂等 / 拒入 / 非法输入进 Failed。 */
enum class ReadingnarthexMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 廊柱数或门洞宽越界被钳回。 */
    CLAMPED,

    /** 门洞宽与廊柱组合越过穿堂闸门。 */
    DRAUGHTY,

    /** 连续同柱同门，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / draughty）/ Empty（未设廊柱）/ Failed。 */
enum class ReadingnarthexStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
