package io.legado.app.core.inkburst.step

import kotlin.math.exp

/**
 * 欧拉积分器：位置显式欧拉推进，阻力按解析指数衰减，寿命随步长扣减。
 *
 * 〔为什么用解析阻力而非逐帧离散乘子〕离散乘子 (1-k·dt) 在大步长下会过冲甚至反向；
 * 指数衰减 exp(-k·dt) 是连续阻尼的闭式解，任意步长速度单调趋零，不会振荡。
 * 位置仍用显式欧拉（x += v·dt），墨爆步长小、速度低，精度足够且实现直白可复算。
 *
 * 〔分工边界〕本件只推进一步；不回收到期粒、不叠加风场、不碰边界。
 * 既有对照 FQN：core.motion.particle.ParticleLife 只做寿命递减与进度归一；
 * 本件含位移 / 速度积分与阻力衰减，按 FQN 隔离。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机；同输入两次推进必得同一新态。
 */
object EulerIntegrator {

    /**
     * 推进一步。
     *
     * @param p 当前粒子快照
     * @param spec 步进规格
     * @param dtMs 帧步长（ms）；≤0 时原样返回，坏帧不移位也不倒扣寿命
     */
    fun integrate(p: BurstParticle, spec: StepSpec, dtMs: Long): BurstParticle {
        // 坏帧口径：步长非正不推进，避免寿命被倒扣、位置回跳。
        if (dtMs <= 0L) return p
        val dt = dtMs / 1000.0
        if (!dt.isFinite()) return p

        // 阻力闭式衰减：速度乘 exp(-drag·dt)；重力仅叠加到垂直方向（向下为正）。
        val decay = exp(-spec.safeDrag * dt)
        val nvx = p.vx * decay
        val nvy = p.vy * decay + spec.gravity * dt
        // 显式欧拉：位置用上一步速度推进；先位移后阻尼的顺序在此固定，回放一致。
        val nx = p.x + p.vx * dt
        val ny = p.y + p.vy * dt
        val nLife = (p.lifeMs - dtMs).coerceAtLeast(0L)
        val nAge = p.ageMs + dtMs
        return p.copy(x = nx, y = ny, vx = nvx, vy = nvy, lifeMs = nLife, ageMs = nAge)
    }
}
