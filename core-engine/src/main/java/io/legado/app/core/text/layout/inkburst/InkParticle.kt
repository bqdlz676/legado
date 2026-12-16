package io.legado.app.core.text.layout.inkburst

import kotlin.math.hypot

/**
 * 墨爆单粒子（不可变快照语义；推进 / 回收由 Decay、Recycle 另出副本，不改本对象）。
 *
 * 口径：
 *  - [lifeMs] ≤ 0 视为 [invalid]：出生即非法，不参与存活判定与统计平均；
 *  - [ageMs] 为已耗寿命（毫秒），[progress] 归一到 0..1，越界钳入；
 *  - [isAlive] = 非 invalid 且未到寿；到寿当帧 progress 已钳到 1，不再算活。
 *
 * @param id 同批内单调身份号；仅作回显，不复用旧号。
 * @param x 坐标 x（内核坐标系，单位由接线层约定）。
 * @param y 坐标 y。
 * @param vx 速度 x 分量（坐标单位 / 毫秒）。
 * @param vy 速度 y 分量（坐标单位 / 毫秒）。
 * @param lifeMs 总寿命（毫秒）；≤0 非法。
 * @param ageMs 已耗寿命（毫秒）。
 * @param seed 派生本粒子的随机种子回显，便于复现单帧。
 */
data class InkParticle(
    val id: Long,
    val x: Double,
    val y: Double,
    val vx: Double,
    val vy: Double,
    val lifeMs: Long,
    val ageMs: Long,
    val seed: Long,
) {
    /** 寿命 ≤0 即非法：负寿命语义不成立，入口先拦，不拖进物理积分。 */
    val invalid: Boolean get() = lifeMs <= 0L

    /** 寿命进度 0..1；非法粒子按 0 收口，age 越界钳入，非法寿命不除零。 */
    val progress: Double
        get() = when {
            invalid -> 0.0
            else -> (ageMs.toDouble() / lifeMs).coerceIn(0.0, 1.0)
        }

    /** 存活：非非法且未到寿。到寿与非法一并回收，不留在下一帧。 */
    val isAlive: Boolean get() = !invalid && ageMs < lifeMs

    /** 当前速率标量（坐标单位 / 毫秒）；静止阈值判定与平均速度都用它。 */
    val speed: Double get() = hypot(vx, vy)

    companion object {
        /** 速度低于此值（坐标单位 / 毫秒）按静止处理：消除浮点残速造成的无限微抖。 */
        const val REST_SPEED: Double = 1e-3
    }
}
