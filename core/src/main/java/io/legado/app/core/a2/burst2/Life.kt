package io.legado.app.core.a2.burst2

import kotlin.math.max

/** 单粒子的寿命帧与初始位置；寿命由本层扣减，初始位置只做位移基准。 */
data class LifeParticle(val id: Int, val x0: Double, val y0: Double, val lifeFrames: Int)

/**
 * 单粒子一帧后的存活状态。
 *
 * @param id 粒子编号，与入参 LifeParticle.id 对齐
 * @param alive 本帧是否仍在活跃集；dead 粒子不进 active 列表
 * @param x 推进后的横坐标
 * @param y 推进后的纵坐标
 * @param remainingFrames 剩余寿命帧；耗尽为 0 并剔除
 */
data class LifeStep(
    val id: Int,
    val alive: Boolean,
    val x: Double,
    val y: Double,
    val remainingFrames: Int,
)

/**
 * 寿命推进结果。
 *
 * @param active 仍存活粒子的状态列表
 * @param deadCount 本步寿命耗尽被剔除的粒子数
 * @param invalid 初速非法（≤0 或非有限），速度已归 0
 */
data class LifeResult(
    val active: List<LifeStep>,
    val deadCount: Int,
    val invalid: Boolean,
)

/**
 * 寿命线性衰减叠加重力抛体位移。
 *
 * 为什么寿命扣减只做线性：爆墨粒子的消亡观感是均匀变暗，曲线衰减属于渲染层
 * 表现，内核先把「还剩几帧」这件事算准；抛体位移按匀速水平 + 重力二次项，
 * 重力方向在纵坐标上向下为正。
 */
object Life {

    /**
     * 推进 elapsedFrames 帧。
     *
     * @param particles 待推进粒子
     * @param velocity 初速；≤0 或非有限判 invalid 并归 0
     * @param gravity 重力加速度；非有限兜底为 0，不抛异常
     * @param elapsedFrames 已过帧数；负值钳为 0
     */
    fun advance(
        particles: List<LifeParticle>,
        velocity: Double,
        gravity: Double,
        elapsedFrames: Int,
    ): LifeResult {
        val invalid = !velocity.isFinite() || velocity <= 0.0
        val v = if (invalid) 0.0 else velocity
        val g = if (gravity.isFinite()) gravity else 0.0
        val t = max(0, elapsedFrames)

        val active = mutableListOf<LifeStep>()
        var dead = 0
        for (particle in particles) {
            val remaining = particle.lifeFrames - t
            if (remaining <= 0) {
                dead++
                continue
            }
            val x = particle.x0 + v * t
            val y = particle.y0 - v * t + 0.5 * g * t * t
            active.add(
                LifeStep(
                    id = particle.id,
                    alive = true,
                    x = x,
                    y = y,
                    remainingFrames = remaining,
                )
            )
        }
        return LifeResult(active = active, deadCount = dead, invalid = invalid)
    }
}
