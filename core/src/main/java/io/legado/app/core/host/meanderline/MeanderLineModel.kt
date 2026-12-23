package io.legado.app.core.host.meanderline

/**
 * 回纹边饰·线排测算输入模型：边宽、单元边长。
 *
 * nowMs 由外层注入，本包不触碰时钟；边长与边宽均为整数像素。
 */
data class MeanderLineModel(
    val borderWidth: Long,
    val unitSide: Int,
    val nowMs: Long
)

/** 线排测算四态：就绪 / 降级 / 空态 / 失败，禁 null 兜底。 */
sealed class MeanderLineState {

    /** 边长可在边宽内排下完整单元，给出单元个数、末单元余宽与半单元补件判断。 */
    data class Ready(val stats: MeanderLineStats) : MeanderLineState()

    /** 单个边长即超过边宽，完整单元个数收缩为 0，余宽取整条边宽。 */
    data class Degraded(val stats: MeanderLineStats, val reason: String) : MeanderLineState()

    /** 边宽为零或边长为零，线排无法成立。 */
    data class Empty(val reason: String) : MeanderLineState()

    /** 边宽为负、边长为负等非法输入。 */
    data class Failed(val reason: String) : MeanderLineState()
}
