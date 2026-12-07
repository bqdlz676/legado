package io.legado.app.core.host.cloudstep

/**
 * 云纹压印·涡卷测算输入模型：涡卷半径、线宽。
 *
 * nowMs 由外层注入，本包不触碰时钟；半径与线宽均为整数像素。
 */
data class CloudStepModel(
    val radius: Int,
    val lineWidth: Int,
    val nowMs: Long
)

/** 涡卷测算四态：就绪 / 降级 / 空态 / 失败，禁 null 兜底。 */
sealed class CloudStepState {

    /** 线宽不逾半径之三分之一，涡圈互不糊连，给出涡圈数与建议线宽。 */
    data class Ready(val stats: CloudStepStats) : CloudStepState()

    /** 线宽逾半径之三分之一，涡圈有糊连之虞，仍按现参数给数并提示收窄线宽。 */
    data class Degraded(val stats: CloudStepStats, val reason: String) : CloudStepState()

    /** 半径为零或线宽为零，涡卷参照系无法成立。 */
    data class Empty(val reason: String) : CloudStepState()

    /** 半径为负、线宽为负等非法输入。 */
    data class Failed(val reason: String) : CloudStepState()
}
