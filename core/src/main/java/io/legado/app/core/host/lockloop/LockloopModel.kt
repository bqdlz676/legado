package io.legado.app.core.host.lockloop

/**
 * 回字锁纹·环框输入模型：外框边长、内框边长。
 *
 * nowMs 由外层注入，本包不触碰时钟；两边长均为整数像素。
 */
data class LockloopModel(
    val outer: Int,
    val inner: Int,
    val nowMs: Long
)

/** 回字环框四态：就绪 / 降级 / 空态 / 失败，禁 null 兜底。 */
sealed class LockloopState {

    /** 内框不小于外框三分之一，环框可正常落版。 */
    data class Ready(val stats: LockloopStats) : LockloopState()

    /** 内框过小但参数仍可成框，按现参数给数并提示放宽内框。 */
    data class Degraded(val stats: LockloopStats, val reason: String) : LockloopState()

    /** 外框为零、内框为零，环框参照系无法成立。 */
    data class Empty(val reason: String) : LockloopState()

    /** 边长为负、内框大于外框等非法输入。 */
    data class Failed(val reason: String) : LockloopState()
}
