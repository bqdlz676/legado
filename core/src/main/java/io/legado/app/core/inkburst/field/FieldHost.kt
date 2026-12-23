package io.legado.app.core.inkburst.field

import io.legado.app.core.inkburst.step.BurstParticle

/**
 * 场组合器：风场叠加 → 近邻互斥 → 边界软回弹，一帧内按固定顺序收口。
 *
 * 〔为什么顺序固定〕先加风加速、再加排斥增量、最后边界回弹：
 * 回弹以叠加后的速度为准，避免风把已贴墙粒子又推出界；顺序写死便于回放复算。
 *
 * 〔分工边界〕本件不积分位移、不判寿命；只改速度与越界位置。
 * 既有对照 FQN：core.map3d.ElevationField 是地形高度场查询；本件是粒子环境力场，按 FQN 隔离。
 */
class FieldHost(
    private val bounds: RectBounds,
    private val wind: WindField,
    private val repelRadius: Double,
    private val repelStrength: Double,
    private val restitution: Double,
) {

    /**
     * 对一帧在场粒子施加环境场。
     *
     * @param particles 在场粒子
     * @param tMs 已播放时长（ms）：风场相位用，不读系统钟
     * @param dtMs 帧步长（ms）：风加速按步长折算到速度增量
     */
    fun apply(particles: List<BurstParticle>, tMs: Long, dtMs: Long): List<BurstParticle> {
        if (particles.isEmpty()) return emptyList()
        val dt = if (dtMs <= 0L) 0.0 else dtMs / 1000.0

        // 第一步：风场加速叠加到速度（风向量 px/秒 × dt 折成速度增量）。
        val afterWind = particles.map { p ->
            val w = wind.at(p.x, p.y, tMs)
            p.copy(vx = p.vx + w.wx * dt, vy = p.vy + w.wy * dt)
        }
        // 第二步：近邻互斥增量叠加，增量表按 id 索引。
        val deltas = Repulsion.compute(afterWind, repelRadius, repelStrength)
        val byId = deltas.associateBy { it.id }
        val afterRepel = afterWind.map { p ->
            val d = byId[p.id]
            if (d == null) p else p.copy(vx = p.vx + d.dx, vy = p.vy + d.dy)
        }
        // 第三步：边界软回弹，逐粒夹回与反向。
        return afterRepel.map { p -> SoftBounds.bounce(p, bounds, restitution).particle }
    }
}
