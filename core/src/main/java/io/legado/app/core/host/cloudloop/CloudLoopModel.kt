package io.legado.app.core.host.cloudloop

/**
 * 云纹压印·云头排布输入模型：云头数、本宽。
 *
 * nowMs 由外层注入，本包不触碰时钟；云头数与本宽均为整数像素。
 */
data class CloudLoopModel(
    val headCount: Int,
    val boardWidth: Int,
    val nowMs: Long
)

/** 云头排布四态：就绪 / 降级 / 空态 / 失败，禁 null 兜底。 */
sealed class CloudLoopState {

    /** 单云宽未逾本宽之半，云头可均匀落版，给出单云宽、间隙与建议云宽。 */
    data class Ready(val stats: CloudLoopStats) : CloudLoopState()

    /** 单云宽逾本宽之半，云头显得过饱，仍按现参数给数并提示缩云。 */
    data class Degraded(val stats: CloudLoopStats, val reason: String) : CloudLoopState()

    /** 云头为零或本宽为零，排布参照系无法成立。 */
    data class Empty(val reason: String) : CloudLoopState()

    /** 云头数为负、本宽为负等非法输入。 */
    data class Failed(val reason: String) : CloudLoopState()
}
