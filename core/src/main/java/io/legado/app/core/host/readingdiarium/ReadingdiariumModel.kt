package io.legado.app.core.host.readingdiarium

/**
 * 阅读日志房纯数据模型（为什么这样做：把日志册数与编年跨度折算成检索脉络与是否断档的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 日志房规格（不可变，外部只读）。
 *
 * @property journalCount 日志册数，钳到 [1, 200]（判据①）。
 * @property yearSpan 编年跨度（年），钳到 [1, 100]（判据②）。
 */
data class DiariumSpec(
    val journalCount: Int,
    val yearSpan: Int,
)

/**
 * 日志房状态快照（不可变，外部只读）。
 *
 * @property spec 当前日志房规格；未设册数时两值恒 0（判据⑥ Empty 口径）。
 * @property continuity 检索脉络归一值，钳到 [0, 1]（判据③）。
 * @property gapped 册数严格小于跨度两倍时判断档（判据④）。
 */
data class DiariumState(
    val spec: DiariumSpec,
    val continuity: Float,
    val gapped: Boolean,
)

/** 事件封闭集合：日志房发动作，脉络规则收口在 [ReadingdiariumHost]。 */
sealed interface ReadingdiariumEvent {

    /** 设日志册数；越界钳到 [1, 200]，连续同册同跨幂等（判据①⑤）。 */
    data class SetJournals(val n: Int) : ReadingdiariumEvent

    /** 设编年跨度；越界钳到 [1, 100]，连续同跨同册幂等（判据②⑤）。 */
    data class SetSpan(val y: Int) : ReadingdiariumEvent

    /** 复位到未设册数态；累计统计不清零。 */
    data object Reset : ReadingdiariumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 断档 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingdiariumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 册数或跨度越界被钳回。 */
    CLAMPED,

    /** 册数落入断档闸门以内，判断档。 */
    GAPPED,

    /** 连续同册同跨，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / gapped）/ Empty（未设册数）/ Failed。 */
enum class ReadingdiariumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
