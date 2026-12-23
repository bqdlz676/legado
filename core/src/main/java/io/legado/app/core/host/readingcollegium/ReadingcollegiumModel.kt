package io.legado.app.core.host.readingcollegium

/**
 * 阅读学人共读厅纯数据模型（为什么这样做：把座圈数与议题册数折算成讨论热度与是否喧闹的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 共读厅规格（不可变，外部只读）。
 *
 * @property seatRingCount 座圈数，钳到 [1, 12]（判据①）。
 * @property topicVolumeCount 议题册数，钳到 [1, 60]（判据②）。
 */
data class CollegiumSpec(
    val seatRingCount: Int,
    val topicVolumeCount: Int,
)

/**
 * 共读厅状态快照（不可变，外部只读）。
 *
 * @property spec 当前共读厅规格；未设座圈时座圈恒 0、册数 0（判据⑥ Empty 口径）。
 * @property liveliness 讨论热度归一值，钳到 [0, 1]（判据③）。
 * @property noisy 热度严格大于 0.9 时判为喧闹（判据④）。
 */
data class CollegiumState(
    val spec: CollegiumSpec,
    val liveliness: Float,
    val noisy: Boolean,
)

/** 事件封闭集合：阅读学人共读厅发动作，共读厅规则收口在 [ReadingcollegiumHost]。 */
sealed interface ReadingcollegiumEvent {

    /** 设座圈数；越界钳到 [1, 12]，连续同座圈同册数幂等（判据①⑤）。 */
    data class SetSeats(val n: Int) : ReadingcollegiumEvent

    /** 设议题册数；越界钳到 [1, 60]，连续同册数同座圈幂等（判据②⑤）。 */
    data class SetVolumes(val v: Int) : ReadingcollegiumEvent

    /** 复位到未设座圈态；累计统计不清零。 */
    data object Reset : ReadingcollegiumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 喧闹 / 同参幂等 / 空态拒入 / 终态保留位。 */
enum class ReadingcollegiumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 座圈或册数越界被钳回。 */
    CLAMPED,

    /** 热度高于喧闹闸门，共读厅判喧闹。 */
    NOISY,

    /** 连续同座圈同册数，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 终态保留位：本包输入均为 Int，当前无非有限通道，预留对称收口。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / noisy）/ Empty（未设座圈）/ Failed（保留终态）。 */
enum class ReadingcollegiumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
