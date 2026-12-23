package io.legado.app.core.host.lockweight

/**
 * 回字锁纹·压深输入模型：压深、纸厚。
 *
 * nowMs 由外层注入，本包不触碰时钟；压深与纸厚均为整数层级。
 */
data class LockweightModel(
    val pressDepth: Int,
    val paperThickness: Int,
    val nowMs: Long
)

/** 压深测算四态：就绪 / 降级 / 空态 / 失败，禁 null 兜底。 */
sealed class LockweightState {

    /** 压深未逾纸厚五分之三，凸面保留充分，可正常压印。 */
    data class Ready(val stats: LockweightStats) : LockweightState()

    /** 压深逾纸厚五分之三，已判压穿，仍给凸高并提示回落压深。 */
    data class Degraded(val stats: LockweightStats, val reason: String) : LockweightState()

    /** 压深为零或纸厚为零，压深参照系无法成立。 */
    data class Empty(val reason: String) : LockweightState()

    /** 压深为负、纸厚为负等非法输入。 */
    data class Failed(val reason: String) : LockweightState()
}
