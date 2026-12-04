package io.legado.app.core.a2.scrollx2

import kotlin.math.abs

/** 惯性衰减结果：衰减到停止阈内标 settled；参数非法单列。 */
sealed interface FlingOutcome {

    /**
     * 自然停住。
     *
     * @param steps 衰减步数
     * @param distance 衰减阶段累计滑动距离（按每步速度求和，单位与初速一致）
     * @param finalVelocity 停住时剩余速度，已在停止阈之内
     */
    data class Settled(val steps: Int, val distance: Double, val finalVelocity: Double) : FlingOutcome

    /** 摩擦系数或停止阈非法，不做衰减。 */
    object Invalid : FlingOutcome
}

/**
 * 惯性衰减：速度按摩擦系数逐拍乘算，落到停止阈以下即 settled。
 *
 * 为什么用乘性衰减而不是线性扣减：真实惯性是阻力与速度成正比，速度越慢滑得越短，
 * 乘性曲线跟手；线性扣减会在低速段拖出一段匀速尾巴。
 */
object Fling {

    /** 默认停止速度：低于 30px/s 体感已停，再衰减只是拖尾，截住不继续算。 */
    const val DEFAULT_STOP_VELOCITY = 30.0

    /** 步数兜底上限：摩擦接近 1 时衰减极慢，封顶 1000 步防死循环；正常体感几十步内停住。 */
    private const val MAX_STEPS = 1000

    /**
     * 跑一次惯性衰减。
     *
     * @param initialVelocity 初速度；绝对值已在阈内则零步 settled
     * @param friction 每步摩擦系数，必须在 (0,1)；<=0 直接消失或换向，>=1 永不停止，均判 invalid
     * @param stopVelocity 停止速度阈；<=0 判 invalid
     */
    fun fling(
        initialVelocity: Double,
        friction: Double,
        stopVelocity: Double = DEFAULT_STOP_VELOCITY,
    ): FlingOutcome {
        if (friction <= 0.0 || friction >= 1.0) return FlingOutcome.Invalid
        if (stopVelocity <= 0.0) return FlingOutcome.Invalid
        if (abs(initialVelocity) <= stopVelocity) {
            return FlingOutcome.Settled(steps = 0, distance = 0.0, finalVelocity = initialVelocity)
        }
        var velocity = initialVelocity
        var distance = 0.0
        var steps = 0
        while (abs(velocity) > stopVelocity && steps < MAX_STEPS) {
            distance += velocity
            velocity *= friction
            steps += 1
        }
        return FlingOutcome.Settled(steps = steps, distance = distance, finalVelocity = velocity)
    }
}
