package io.legado.app.core.host.flapwidth

/**
 * 折口加宽建议 · 纯厚度模型（为什么这样做：把折口最小宽建议与加宽触发判定收口成不可变整数快照；
 * 适用条件：纯 JVM 调度层，不持有画布与平台类型，本包与其他 host 子包互不 import）。
 *
 * 口径：最小宽建议 = 书脊厚整除 2 + 纸厚 × 常系数；纸厚为除数，取参前先判零。
 */

/**
 * 折口建议结果快照（不可变，外部只读）。
 *
 * @property spineT 书脊厚；@property paperT 纸厚。
 * @property sheets 折算纸张数 = 书脊厚 / 纸厚；@property minFlapW 折口最小宽建议。
 * @property widen 是否触发加宽；@property bySpine 加宽是否由书脊厚触发。
 */
data class WidthResult(
    val spineT: Int,
    val paperT: Int,
    val sheets: Int,
    val minFlapW: Int,
    val widen: Boolean,
    val bySpine: Boolean,
)

/** 事件封闭集合：携入书脊厚与纸厚 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface FlapwidthEvent {

    /** 携入书脊厚 spineT 与纸厚 paperT；nowMs 为接线侧时间戳，仅打点不参与判定。 */
    data class SetThickness(val spineT: Int, val paperT: Int, val nowMs: Long) : FlapwidthEvent

    /** 复位到无厚度态；累计统计不清零。 */
    data object Reset : FlapwidthEvent
}

/** 本包内收口标记：常规 / 触发加宽 / 空态拒入 / 幂等 / 非法输入 / 复位。 */
enum class FlapwidthMark {

    /** 常规接受，未触发加宽。 */
    PLAIN,

    /** 达到加宽阈值，转降级建议加宽。 */
    WIDEN,

    /** 尚无厚度信息，动作落空态。 */
    EMPTY,

    /** Failed 或空态下被挡回的动作。 */
    REJECTED,

    /** 连续相同厚度，状态未改。 */
    IDEMPOTENT,

    /** 非法整数输入进 Failed。 */
    INVALID,

    /** 复位事件。 */
    RESET,
}

/** 宿主四态：Ready（无需加宽）/ Degraded（建议加宽）/ Empty（尚无厚度）/ Failed（非法输入）。 */
enum class FlapwidthStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
