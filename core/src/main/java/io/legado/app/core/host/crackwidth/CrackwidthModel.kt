package io.legado.app.core.host.crackwidth

/**
 * 冰裂纹缝宽模型（为什么这样做：把裂纹宽、描绘线宽、可见缝、过粗标记与建议宽收口成不可变整数快照；
 * 适用条件：纯 JVM 调度层，不持有画布与平台类型，本包与其他 host 子包互不 import）。
 *
 * 口径：可见缝 = 裂纹宽 > 线宽；缝差 = 可见时裂纹宽 − 线宽，不可见记 0；
 * 过粗 = 裂纹宽 > 6；建议宽 = 过粗取 6，裂纹窄于线宽取线宽，否则取裂纹宽。全整数，不取浮点。
 */

/**
 * 缝宽结果快照（不可变，外部只读）。
 *
 * @property crackWidth 裂纹宽；@property lineWeight 描绘线宽。
 * @property visibleSeam 是否露出可见缝；@property seamGap 可见缝余量。
 * @property tooThick 是否过粗；@property suggestedWidth 建议宽。
 */
data class CrackwidthResult(
    val crackWidth: Int,
    val lineWeight: Int,
    val visibleSeam: Boolean,
    val seamGap: Int,
    val tooThick: Boolean,
    val suggestedWidth: Int,
)

/** 事件封闭集合：携入裂纹宽、线宽 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface CrackwidthEvent {

    /** 携入裂纹宽 crackWidth、线宽 lineWeight；nowMs 仅打点不参与缝宽判定。 */
    data class SetWidth(val crackWidth: Int, val lineWeight: Int, val nowMs: Long) : CrackwidthEvent

    /** 复位到未取规格态；累计统计不清零。 */
    data object Reset : CrackwidthEvent
}

/** 本包内收口标记：常规 / 缝被线覆 / 过粗 / 空态 / 拒入 / 幂等 / 非法 / 复位。 */
enum class CrackwidthMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 裂纹窄于线宽，缝被线盖住。 */
    INVISIBLE,

    /** 裂纹宽过 6，落笔过粗。 */
    THICK,

    /** 裂纹宽为 0，动作落空态。 */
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

/** 宿主四态：Ready / Degraded（不可见或过粗）/ Empty（裂纹宽为 0）/ Failed（非法输入）。 */
enum class CrackwidthStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
