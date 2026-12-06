package io.legado.app.core.host.readingarmarium

/**
 * 阅读藏书橱（armarium）纯数据模型（为什么这样做：把格层数与卷册数归一后的检索可达、
 * 受潮判定收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，
 * 本包与其他 host 子包互不 import）。
 */

/**
 * 藏书橱规格（不可变，外部只读）。
 *
 * @property shelfCount 格层数，钳到 [1, 8]（判据①）。
 * @property volumeCount 卷册数，钳到 [10, 600]（判据②）。
 */
data class ArmariumSpec(
    val shelfCount: Int,
    val volumeCount: Int,
)

/**
 * 藏书橱状态快照（不可变，外部只读）。
 *
 * @property spec 当前藏书橱规格；未设格层时限取下限、卷册数取下限（判据⑥ Empty）。
 * @property retrievability 检索可达归一值，钳到 [0, 1]（判据③）。
 * @property damp 是否受潮；格层数大于等于 7 为 true（判据④）。
 */
data class ArmariumState(
    val spec: ArmariumSpec,
    val retrievability: Float,
    val damp: Boolean,
)

/** 事件封闭集合：排版侧发动作，藏书橱规则收口在 [ReadingarmariumHost]。 */
sealed interface ReadingarmariumEvent {

    /** 设格层数；越界钳到 [1, 8]，同格层同卷册幂等（判据①⑤）。 */
    data class SetShelves(val n: Int) : ReadingarmariumEvent

    /** 设卷册数；越界钳到 [10, 600]，同格层同卷册幂等（判据②⑤）。 */
    data class SetVolumes(val n: Int) : ReadingarmariumEvent

    /** 复位到无格层态；累计统计不清零。 */
    data object Reset : ReadingarmariumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 受潮 / 同参幂等 / 拒入 / 非有限输入进 Failed。 */
enum class ReadingarmariumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 格层或卷册越界被钳回。 */
    CLAMPED,

    /** 格层过高，橱内受潮。 */
    DAMP,

    /** 连续同格层同卷册，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / damp）/ Empty（未设格层）/ Failed。 */
enum class ReadingarmariumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
