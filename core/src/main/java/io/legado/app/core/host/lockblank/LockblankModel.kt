package io.legado.app.core.host.lockblank

/**
 * 回字锁纹·空态输入模型：外框边长、内框边长、环宽。
 *
 * nowMs 由外层注入，本包不触碰时钟；三项尺寸均为整数像素。
 */
data class LockblankModel(
    val outer: Int,
    val inner: Int,
    val ringWidth: Int,
    val nowMs: Long
)

/** 空态判别四态：就绪 / 降级 / 空态 / 失败，禁 null 兜底。 */
sealed class LockblankState {

    /** 外内框与环宽齐备，文案键指向就绪态。 */
    data class Ready(val stats: LockblankStats) : LockblankState()

    /** 参数勉强成立但存在偏斜，按现参数给文案并提示校正。 */
    data class Degraded(val stats: LockblankStats, val reason: String) : LockblankState()

    /** 外框为零、内框非法或环宽为零，给出空态文案键与建议。 */
    data class Empty(
        val copyKey: String,
        val suggestion: String,
        val reason: String
    ) : LockblankState()

    /** 尺寸为负等非法输入。 */
    data class Failed(val reason: String) : LockblankState()
}
