package io.legado.app.core.inkburst.step

/**
 * 到期回收器：按剩余寿命分拣存活 / 回收，保持原顺序稳定输出。
 *
 * 〔为什么需要本件〕回收口径独立于积分：一帧结束后统一分拣，存活粒进下一场景，
 * 到期粒的 id 序列留痕，供池位复用与回放核对。
 *
 * 〔分工边界〕本件只分拣；不推进寿命、不改速度。既有对照 FQN：
 * core.motion.particle.ParticleCull 按权重超预算淘汰；本件按自然寿命到期回收，按 FQN 隔离。
 */
object Recycler {

    /**
     * 回收回执。
     *
     * @property alive 存活粒子（保持入参顺序）
     * @property recycledIds 到期粒子 id（按入参顺序）
     */
    data class RecycleResult(
        val alive: List<BurstParticle>,
        val recycledIds: List<Int>,
    ) {
        /** 存活数 + 回收数 = 入参总数，供调用侧核对。 */
        val total: Int get() = alive.size + recycledIds.size
    }

    /**
     * 分拣一批粒子：lifeMs ≤0 进回收序列，其余留在存活表。
     */
    fun recycle(particles: List<BurstParticle>): RecycleResult {
        val alive = ArrayList<BurstParticle>()
        val recycled = ArrayList<Int>()
        for (p in particles) {
            // 判据只看 lifeMs，不看能量或位置，避免回收口径随风场漂移。
            if (p.isExpired) recycled.add(p.id) else alive.add(p)
        }
        return RecycleResult(alive = alive, recycledIds = recycled)
    }
}
