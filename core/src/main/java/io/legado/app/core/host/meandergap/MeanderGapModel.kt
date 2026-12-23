package io.legado.app.core.host.meandergap

/**
 * 回纹边饰·间隙测算输入模型：单元间隙、线宽。
 *
 * nowMs 由外层注入，本包不触碰时钟；间隙与线宽均为整数像素。
 */
data class MeanderGapModel(
    val gap: Int,
    val lineWidth: Int,
    val nowMs: Long
)

/** 间隙测算四态：就绪 / 降级 / 空态 / 失败，禁 null 兜底。 */
sealed class MeanderGapState {

    /** 间隙大于线宽，笔画互不粘连，给出建议隙与单格占宽。 */
    data class Ready(val stats: MeanderGapStats) : MeanderGapState()

    /** 间隙不大于线宽、笔画存在粘连，仍按现参数给数并提示加宽间隙。 */
    data class Degraded(val stats: MeanderGapStats, val reason: String) : MeanderGapState()

    /** 线宽为零，间隙参照系无法成立。 */
    data class Empty(val reason: String) : MeanderGapState()

    /** 间隙为负、线宽为负等非法输入。 */
    data class Failed(val reason: String) : MeanderGapState()
}
