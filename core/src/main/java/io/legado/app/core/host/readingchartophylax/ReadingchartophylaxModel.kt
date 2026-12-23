package io.legado.app.core.host.readingchartophylax

/**
 * 阅读典籍掌守处纯数据模型（为什么这样做：把函匣数与钤印等级折算成调阅权限层级与是否滞办的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 掌守规格（不可变，外部只读）。
 *
 * @property capsaCount 函匣数，钳到 [1, 60]（判据①）。
 * @property sealGrade 钤印等级，钳到 [0, 6]（判据②）。
 */
data class ChartophylaxSpec(
    val capsaCount: Int,
    val sealGrade: Int,
)

/**
 * 掌守状态快照（不可变，外部只读）。
 *
 * @property spec 当前掌守规格；未设函匣数时函匣恒 0、印级 0（判据⑥ Empty 口径）。
 * @property authority 调阅权限层级归一值，钳到 [0, 1]（判据③）。
 * @property pending 印级不高于 1 且函匣数严格大于 30 时判滞办（判据④）。
 */
data class ChartophylaxState(
    val spec: ChartophylaxSpec,
    val authority: Float,
    val pending: Boolean,
)

/** 事件封闭集合：典籍掌守处发动作，掌守规则收口在 [ReadingchartophylaxHost]。 */
sealed interface ReadingchartophylaxEvent {

    /** 设函匣数；越界钳到 [1, 60]，连续同函匣同印级幂等（判据①⑤）。 */
    data class SetCapsae(val n: Int) : ReadingchartophylaxEvent

    /** 设钤印等级；越界钳到 [0, 6]，连续同印级同函匣幂等（判据②⑤）。 */
    data class SetSeal(val g: Int) : ReadingchartophylaxEvent

    /** 复位到未设函匣态；累计统计不清零。 */
    data object Reset : ReadingchartophylaxEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 滞办 / 同参幂等 / 空态拒入 / 异常输入进 Failed。 */
enum class ReadingchartophylaxMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 函匣数或印级越界被钳回。 */
    CLAMPED,

    /** 低印级配多函匣，掌守处判滞办。 */
    PENDING,

    /** 连续同函匣同印级，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 异常输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / pending）/ Empty（未设函匣）/ Failed（保留终态）。 */
enum class ReadingchartophylaxStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
