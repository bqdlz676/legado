package io.legado.app.core.host.lockstep

/**
 * 回字锁纹·环序输入模型：环数、单环宽。
 *
 * nowMs 由外层注入，本包不触碰时钟；环数与环宽均为整数像素。
 */
data class LockstepModel(
    val ringCount: Int,
    val ringWidth: Int,
    val nowMs: Long
)

/** 环序排布四态：就绪 / 降级 / 空态 / 失败，禁 null 兜底。 */
sealed class LockstepState {

    /** 环数未逾五道，各环可按环宽整数倍依次落版。 */
    data class Ready(val stats: LockstepStats) : LockstepState()

    /** 环数逾五道，仍按现参数给偏移并提示限层。 */
    data class Degraded(val stats: LockstepStats, val reason: String) : LockstepState()

    /** 环数为零或环宽为零，环序参照系无法成立。 */
    data class Empty(val reason: String) : LockstepState()

    /** 环数为负、环宽为负等非法输入。 */
    data class Failed(val reason: String) : LockstepState()
}
