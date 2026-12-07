package io.legado.app.core.host.foliocrease

/**
 * 对开折页 · 折线与版心避让模型（纯 JVM 整数；为什么这样做：把折线横坐标、版心左右界
 * 与是否被切收口成不可变整数快照，偏移像素与建议移位同包内推导；适用条件：不持画布、
 * 不取系统钟、本包与其他 host 子包互不 import，nowMs 一律由接线侧入参）。
 */

/**
 * 折线避让结果快照（不可变，外部只读）。
 *
 * @property sheetW 全张宽 px；@property creaseX 折线横坐标 px；@property bodyL 版心左界。
 * @property bodyR 版心右界；@property bodyW 版心宽。
 * @property cutByCrease 折线是否跨进版心（左界 < 折线 < 右界）。
 * @property offsetPx 被切时折线到最近版心边的像素距；未被切为 0。
 * @property suggestedShift 建议移位：负为左移、正为右移，落到最近版心边外侧 1px；未被切为 0。
 */
data class CreaseResult(
    val sheetW: Int,
    val creaseX: Int,
    val bodyL: Int,
    val bodyR: Int,
    val bodyW: Int,
    val cutByCrease: Boolean,
    val offsetPx: Int,
    val suggestedShift: Int,
)

/** 事件封闭集合：携入折线与版心 / 复位；nowMs 为接线侧时间戳，仅打点不参与几何判定。 */
sealed interface CreaseEvent {

    /** 携入全张宽 sheetW、折线 creaseX、版心左右界 bodyL/bodyR；nowMs 仅作观测打点。 */
    data class SetCrease(
        val sheetW: Int,
        val creaseX: Int,
        val bodyL: Int,
        val bodyR: Int,
        val nowMs: Long,
    ) : CreaseEvent

    /** 复位到无规格态；累计统计不清零。 */
    data object Reset : CreaseEvent
}

/** 本包内收口标记：常规 / 折线出界夹紧 / 空态拒入 / 非法输入 / 幂等 / 复位。 */
enum class CreaseMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 折线横坐标超出全张宽被夹紧到右界。 */
    CLAMPED,

    /** 全张宽为 0 或版心宽为 0，落空态。 */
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

/** 宿主四态：Ready / Degraded（夹紧降级）/ Empty（规格为零）/ Failed（非法输入）。 */
enum class CreaseStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
