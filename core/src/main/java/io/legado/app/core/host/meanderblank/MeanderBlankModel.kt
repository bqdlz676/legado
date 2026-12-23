package io.legado.app.core.host.meanderblank

/**
 * 回纹边饰·空态归集输入模型：边宽、单元边长、线宽。
 *
 * nowMs 由外层注入，本包不触碰时钟；三个量均为整数像素。
 */
data class MeanderBlankModel(
    val borderWidth: Long,
    val unitSide: Int,
    val lineWidth: Int,
    val nowMs: Long
)

/** 空态归集四态：就绪 / 降级 / 空态 / 失败，禁 null 兜底。 */
sealed class MeanderBlankState {

    /** 三项参数齐备且为正，给出可渲染的文案键与空建议。 */
    data class Ready(val stats: MeanderBlankStats) : MeanderBlankState()

    /** 非空态下参数勉强成立但有收缩情形，仍给文案键与建议。 */
    data class Degraded(val stats: MeanderBlankStats, val reason: String) : MeanderBlankState()

    /** 边宽为零 / 单元边长为零 / 线宽非法三种空态，各带文案键与建议。 */
    data class Empty(val stats: MeanderBlankStats, val reason: String) : MeanderBlankState()

    /** 三项参数为负等非法输入，不给空态文案。 */
    data class Failed(val reason: String) : MeanderBlankState()
}
