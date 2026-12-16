package io.legado.app.core.text.layout.inkburst

import kotlin.math.exp
import kotlin.math.hypot

/**
 * 帧推进：阻尼积分 + 重力叠加 + 位移 + 寿命消耗，一帧一份副本。
 *
 * 口径：
 *  - 阻尼按帧积分：保留率 = exp(-dragPerSec · dtSec)，帧率波动下衰减节奏一致，曲线先猛后缓；
 *    dragPerSec < 0 或 > 1 钳到 [0,1] 并在 [DecayStepResult.clamped] 标 `clamped`；
 *  - 速度低于 [InkParticle.REST_SPEED] 直接归零，避免残速无限微抖耗电；
 *  - 非法粒子（lifeMs ≤0）本帧不推进，原样留给 Recycle 清掉，不把坏值传进下一帧。
 */
object Decay {

    /**
     * 推进一帧。
     *
     * @param particles 本帧入口粒子；不被原地修改。
     * @param dtMs 本帧时间步（毫秒）；≤0 或非有限直接原样返回，不半推进。
     * @param dragPerSec 每秒阻尼系数 ∈ [0,1]；0 无阻尼，1 强阻尼。
     * @param gravity 重力加速度（坐标单位 / 毫秒²），正值向下沉墨。
     */
    fun step(
        particles: List<InkParticle>,
        dtMs: Double,
        dragPerSec: Double,
        gravity: Double,
    ): DecayStepResult {
        val dragClamped = dragPerSec < 0.0 || dragPerSec > 1.0
        val drag = if (dragClamped) dragPerSec.coerceIn(0.0, 1.0) else dragPerSec

        if (!dtMs.isFinite() || dtMs <= 0.0) {
            return DecayStepResult(particles.toList(), dragClamped)
        }

        val dtSec = dtMs / 1000.0
        // 指数衰减：单位秒保留率随步长折算到本帧，帧率高低不改变衰减节奏。
        val retain = exp(-drag * dtSec)
        val gravityStep = gravity * dtMs
        val advanced = particles.map { p ->
            if (p.invalid) return@map p
            var vx = p.vx * retain
            var vy = p.vy * retain + gravityStep
            if (hypot(vx, vy) < InkParticle.REST_SPEED) {
                vx = 0.0
                vy = 0.0
            }
            p.copy(
                vx = vx,
                vy = vy,
                x = p.x + vx * dtMs,
                y = p.y + vy * dtMs,
                ageMs = p.ageMs + dtMs.toLong(),
            )
        }
        return DecayStepResult(advanced, dragClamped)
    }
}

/**
 * 单帧推进回执：推进后的粒子 + 本次是否发生过阻尼参数钳制。
 *
 * @param particles 推进后的粒子副本；非法粒子保持原样。
 * @param clamped 阻尼系数越界被钳到 [0,1] 时为真。
 */
data class DecayStepResult(
    val particles: List<InkParticle>,
    val clamped: Boolean,
)
