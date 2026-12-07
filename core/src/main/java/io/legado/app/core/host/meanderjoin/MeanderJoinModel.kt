package io.legado.app.core.host.meanderjoin

/**
 * 回纹边饰·接头测算输入模型：转角数、非转角直段数。
 *
 * nowMs 由外层注入，本包不触碰时钟；段数均为整数。
 */
data class MeanderJoinModel(
    val cornerCount: Int,
    val straightCount: Int,
    val nowMs: Long
)

/** 接头测算四态：就绪 / 降级 / 空态 / 失败，禁 null 兜底。 */
sealed class MeanderJoinState {

    /** 转角段与直段齐备，给出接头数、转角件需求与总段数。 */
    data class Ready(val stats: MeanderJoinStats) : MeanderJoinState()

    /** 仅单边构成（只有直段或只有转角），仍给段数与接头数，标注缺件情形。 */
    data class Degraded(val stats: MeanderJoinStats, val reason: String) : MeanderJoinState()

    /** 转角数与直段数同时为零，无边饰可接。 */
    data class Empty(val reason: String) : MeanderJoinState()

    /** 转角数或直段数为负等非法输入。 */
    data class Failed(val reason: String) : MeanderJoinState()
}
