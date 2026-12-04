package io.legado.app.core.a2.burst2

/**
 * 墨爆画像只读快照。
 *
 * @param burstCount 撒点发射次数
 * @param peakParticles 单撒点粒子数峰值
 * @param dead 寿命耗尽被剔除粒子数
 * @param clamped 角度抖动被钳制次数
 * @param invalid 非法撒点或非法初速次数
 * @param averageAliveFrames 存活粒子平均剩余帧；无存活记录为 0，不除零
 */
data class BurstStats(
    val burstCount: Long,
    val peakParticles: Int,
    val dead: Long,
    val clamped: Long,
    val invalid: Long,
    val averageAliveFrames: Double,
) {

    companion object {
        /** 空基线：全部归零，避免下游对 null 快照拆字段。 */
        val Empty: BurstStats = BurstStats(0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：撒点结果与寿命推进结果就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数与求均值，撒点归 [Seed]、寿命位移归 [Life]。
 */
class BurstStatsRecorder {

    private var burstCount = 0L
    private var peakParticles = 0
    private var dead = 0L
    private var clamped = 0L
    private var invalid = 0L
    private var aliveFrameSum = 0
    private var aliveStepCount = 0L

    /** 上报一次撒点：累计发射次数、粒子峰值与钳制/非法标记。 */
    fun record(seed: SeedResult) {
        burstCount++
        peakParticles = maxOf(peakParticles, seed.particles.size)
        if (seed.clamped) clamped++
        if (seed.invalid) invalid++
    }

    /** 上报一次寿命推进：累计剔除数，并把存活粒子剩余帧纳入均值。 */
    fun record(life: LifeResult) {
        dead += life.deadCount
        if (life.invalid) invalid++
        for (step in life.active) {
            aliveFrameSum += step.remainingFrames
            aliveStepCount++
        }
    }

    /** 取当前计数只读快照；平均存活帧按存活步数摊，无记录返 0 不除零。 */
    fun snapshot(): BurstStats {
        val avg = if (aliveStepCount == 0L) 0.0 else aliveFrameSum.toDouble() / aliveStepCount
        return BurstStats(
            burstCount = burstCount,
            peakParticles = peakParticles,
            dead = dead,
            clamped = clamped,
            invalid = invalid,
            averageAliveFrames = avg,
        )
    }
}
