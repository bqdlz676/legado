package io.legado.app.core.host.tagstrip

/**
 * 便签纸条排版 · 纯整数模型（为什么这样做：把条长、字高折算成可容字数、换行判定与余量像素，
 * 收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布与平台类型，本包与其他 host 子包互不 import）。
 *
 * 口径：单字按方形占位，字宽等于字高；可容字数 = 条长 整除 字高，字高为除数，取参前先判零；
 * 余量像素 = 条长 − 可容字数 × 字高；一行可容字数低于最少行字数即建议折行。
 */

/**
 * 纸条排版结果快照（不可变，外部只读）。
 *
 * @property stripLength 条长（像素）；@property charHeight 字高（像素）。
 * @property capacityChars 一行可容字数；@property needsWrap 是否建议折行。
 * @property sparePx 排满后余量像素。
 */
data class StripResult(
    val stripLength: Int,
    val charHeight: Int,
    val capacityChars: Int,
    val needsWrap: Boolean,
    val sparePx: Int,
)

/** 事件封闭集合：携入条长与字高 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface StripEvent {

    /** 携入条长 stripLength 与字高 charHeight；nowMs 为接线侧时间戳，仅打点不参与判定。 */
    data class SetStrip(val stripLength: Int, val charHeight: Int, val nowMs: Long) : StripEvent

    /** 复位到无纸条态；累计统计不清零。 */
    data object Reset : StripEvent
}

/** 本包内收口标记：常规 / 建议折行 / 空态拒入 / 幂等 / 非法输入 / 复位。 */
enum class StripMark {

    /** 常规接受，一行排得下。 */
    PLAIN,

    /** 一行字数过少，建议折成两行。 */
    WRAP,

    /** 尚无纸条规格，动作落空态。 */
    EMPTY,

    /** Failed 或空态下被挡回的动作。 */
    REJECTED,

    /** 连续相同规格，状态未改。 */
    IDEMPOTENT,

    /** 非法整数输入进 Failed。 */
    INVALID,

    /** 复位事件。 */
    RESET,
}

/** 宿主四态：Ready（一行排得下）/ Degraded（建议折行）/ Empty（尚无规格或条长为零）/ Failed（非法输入）。 */
enum class StripStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
