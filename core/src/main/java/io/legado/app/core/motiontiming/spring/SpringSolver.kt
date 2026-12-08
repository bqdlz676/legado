package io.legado.app.core.motiontiming.spring

/**
 * 弹簧一步求解：半隐式欧拉（先用新速度推进位置），
 * 数值稳定性优于显式欧拉，且单步开销固定，不依赖协程或时钟。
 */
object SpringSolver {

    /** 步长下限毫秒：0 步长会除零/静止，兜底到 1ms。 */
    private const val MIN_DT_MS = 1L

    /** 步长上限毫秒：过大步长易导致震荡发散，限制在单帧量级。 */
    private const val MAX_DT_MS = 64L

    /** 质量兜底值：质量非法时按默认质量处理，避免加速度除零。 */
    private const val FALLBACK_MASS = 1f

    /**
     * 推进一步。
     * @param current 当前位置
     * @param velocity 当前速度（单位：位置/秒）
     * @param target 目标位置
     * @param dtMs 本步时长（毫秒），内部夹到 1..64
     * @return 下一步 (位置, 速度)
     */
    fun step(
        spec: SpringSpec,
        current: Float,
        velocity: Float,
        target: Float,
        dtMs: Long,
    ): Pair<Float, Float> {
        // dtMs 夹 1..64：既防 0 除零，也防大步长发散
        val dtSec = dtMs.coerceIn(MIN_DT_MS, MAX_DT_MS).toFloat() / 1000f
        // mass<=0 兜底 1f：质量为零使加速度除零，非法质量按默认质量计算
        val mass = if (spec.mass <= 0f) FALLBACK_MASS else spec.mass

        val displacement = target - current
        // 胡克回弹力减阻尼力，再除以质量得加速度
        val acceleration = (spec.stiffness * displacement - spec.damping * velocity) / mass
        // 半隐式欧拉：先更新速度，再用新速度推进位置
        val nextVelocity = velocity + acceleration * dtSec
        val nextCurrent = current + nextVelocity * dtSec
        return nextCurrent to nextVelocity
    }
}
