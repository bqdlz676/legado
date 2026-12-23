package io.legado.app.core.host.earprint

/**
 * 书耳排印模型（为什么这样做：把印刷行数、行距、顶留白、耳高与基线 y 坐标收口成不可变整数快照；
 * 适用条件：纯 JVM 调度层，不持有画布与平台类型，本包与其他 host 子包互不 import）。
 *
 * 口径：首行基线 y = 顶留白 + 行距；末行 y = 首行基线 +（行数 − 1）× 行距；
 * 末行 y 严格大于耳高判溢出。全整数运算，不取浮点。
 */

/**
 * 排印结果快照（不可变，外部只读）。
 *
 * @property printLines 印刷内容行数；@property lineGap 行距 px；@property topPad 顶留白 px。
 * @property earH 耳高 px；@property firstBaselineY 首行基线 y；@property lastLineY 末行 y。
 * @property overflow 末行 y 是否超出耳高。
 */
data class EarprintResult(
    val printLines: Int,
    val lineGap: Int,
    val topPad: Int,
    val earH: Int,
    val firstBaselineY: Int,
    val lastLineY: Int,
    val overflow: Boolean,
)

/** 事件封闭集合：携入排印规格 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface EarprintEvent {

    /** 携入行数 printLines、行距 lineGap、顶留白 topPad、耳高 earH；nowMs 仅打点不参与排印判定。 */
    data class SetPrint(
        val printLines: Int,
        val lineGap: Int,
        val topPad: Int,
        val earH: Int,
        val nowMs: Long,
    ) : EarprintEvent

    /** 复位到未取规格态；累计统计不清零。 */
    data object Reset : EarprintEvent
}

/** 本包内收口标记：常规 / 溢出降级 / 空态拒入 / 非法输入 / 幂等 / 复位。 */
enum class EarprintMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 末行超出耳高，溢出降级。 */
    OVERFLOW,

    /** 行数 / 行距 / 耳高为 0，动作落空态。 */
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

/** 宿主四态：Ready / Degraded（溢出降级）/ Empty（规格为 0）/ Failed（非法输入）。 */
enum class EarprintStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
