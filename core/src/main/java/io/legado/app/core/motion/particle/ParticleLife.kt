package io.legado.app.core.motion.particle

/**
 * 粒子生命周期推进与淡出曲线：纯数值，不含渲染与回收逻辑。
 *
 * 〔为什么需要本件〕寿命递减、进度归一、透明度淡出三处口径需要全链路口径一致：进度 0 刚
 * 爆发、1 熄灭；淡出用二次曲线先实后虚，避免整粒墨点硬切消失。
 *
 * 〔分工边界〕本件只推进寿命与算进度 / 透明度；不入池、不判淘汰。既有对照：
 * `ui2/fx/particle/Particle` 是单粒快照数据类；本件是无状态纯函数。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机；同一输入两次计算必得同一结果。
 */
object ParticleLife {

    /**
     * 推进一帧寿命：剩余寿命减 dt，下限 0；dt 非法或 ≤0 不推进。
     *
     * @param life 剩余寿命（秒）
     * @param dt 帧步长（秒）
     */
    fun advance(life: Double, dt: Double): Double {
        val safeLife = life.coerceAtLeast(0.0)
        if (!dt.isFinite() || dt <= 0.0) return safeLife
        return (safeLife - dt).coerceAtLeast(0.0)
    }

    /**
     * 生命周期进度：0 刚爆发 → 1 熄灭；maxLife 非法时收敛到 1（视为已熄灭）。
     */
    fun progress(life: Double, maxLife: Double): Double {
        if (!maxLife.isFinite() || maxLife <= 0.0) return 1.0
        val safeLife = life.coerceAtLeast(0.0)
        return (1.0 - safeLife / maxLife).coerceIn(0.0, 1.0)
    }

    /**
     * 淡出系数：二次曲线 1-p²；p=0 全实，p=1 全透。进度越界夹回 [0,1]。
     */
    fun alpha(progress: Double): Double {
        val p = progress.coerceIn(0.0, 1.0)
        return 1.0 - p * p
    }
}
