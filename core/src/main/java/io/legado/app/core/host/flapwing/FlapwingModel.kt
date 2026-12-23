package io.legado.app.core.host.flapwing

/**
 * 勒口排字 · 纯容量模型（为什么这样做：把勒口可容纳行数、缩字判定与溢出字数收口成不可变整数快照；
 * 适用条件：纯 JVM 调度层，不持有画布与平台类型，本包与其他 host 子包互不 import）。
 *
 * 口径：勒口按竖排计字，行数由勒口宽除以行高得到；每行字数取常整数；溢出 = 书名长 − 容字上限。
 */

/**
 * 勒口排字结果快照（不可变，外部只读）。
 *
 * @property flapW 勒口宽 px；@property titleLen 书名长（字符数）。
 * @property capacityRows 勒口可容纳行数；@property capacityChars 容字上限。
 * @property rowsNeeded 书名所需行数；@property overflowChars 溢出字数。
 * @property shrinkNeeded 是否需要缩字。
 */
data class WingResult(
    val flapW: Int,
    val titleLen: Int,
    val capacityRows: Int,
    val capacityChars: Int,
    val rowsNeeded: Int,
    val overflowChars: Int,
    val shrinkNeeded: Boolean,
)

/** 事件封闭集合：携入勒口宽与书名长 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface FlapwingEvent {

    /** 携入勒口宽 flapW 与书名长 titleLen；nowMs 为接线侧时间戳，仅打点不参与容量判定。 */
    data class SetFlap(val flapW: Int, val titleLen: Int, val nowMs: Long) : FlapwingEvent

    /** 复位到无勒口态；累计统计不清零。 */
    data object Reset : FlapwingEvent
}

/** 本包内收口标记：常规 / 溢出需缩字 / 空态拒入 / 幂等 / 非法输入 / 复位。 */
enum class FlapwingMark {

    /** 参数正常且排得下。 */
    PLAIN,

    /** 书名溢出勒口，需缩字降级。 */
    OVERFLOW,

    /** 勒口宽为 0，动作落空态。 */
    EMPTY,

    /** Failed 或空态下被挡回的动作。 */
    REJECTED,

    /** 连续相同参数，状态未改。 */
    IDEMPOTENT,

    /** 非法整数输入进 Failed。 */
    INVALID,

    /** 复位事件。 */
    RESET,
}

/** 宿主四态：Ready（排得下）/ Degraded（溢出需缩字）/ Empty（勒口宽为 0）/ Failed（非法输入）。 */
enum class FlapwingStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
