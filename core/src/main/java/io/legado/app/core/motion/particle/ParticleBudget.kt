package io.legado.app.core.motion.particle

/**
 * 帧预算粒子分配：按本帧耗时在 16.6ms / 33ms 两档间收敛可用粒子数，上下限夹取。
 *
 * 〔为什么需要本件〕墨爆粒子是帧率敏感大户：帧时宽裕给满槽，帧时吃紧降槽，掉帧严重压到
 * 下限。本件把「帧耗时 → 可用粒子数」的纯数值口径收口，发射器只消费结果，不各自砍粒子。
 *
 * 〔分档口径〕
 *  - 帧时 ≤ [FAST_MS]（60fps 档）：给满 [capacity]；
 *  - 帧时介于 [FAST_MS] 与 [SLOW_MS]（30fps 档）：上下限之间取中值；
 *  - 帧时 > [SLOW_MS]：压到 [lowEnd] 下限；
 *  - 帧时非法（NaN / ≤0）按宽裕处理给满槽，坏帧不砍粒子。
 *
 * 〔分工边界〕本件只算数量；不持粒子池、不回收槽位、不读时钟。既有对照：
 * `ui2/fx/budget/FrameBudget` 做帧耗时评级与降档状态机；`core/host/inkparticle` 持画质
 * 档位快照；本件是无状态纯数值分配。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机；同一输入两次计算必得同一结果。
 */
object ParticleBudget {

    /** 宽裕档帧时长上限（ms）：60fps 一帧 16.6ms。 */
    const val FAST_MS: Double = 16.6

    /** 吃紧档帧时长上限（ms）：30fps 一帧 33ms。 */
    const val SLOW_MS: Double = 33.0

    /**
     * 计算本帧可用粒子数。
     *
     * @param frameMs 本帧耗时（ms）；非有限或 ≤0 按宽裕处理
     * @param capacity 常规预算上限（同时在场粒子数）
     * @param lowEnd 低端机 / 掉帧下限；自动夹到 [0, capacity]
     * @return 夹取后的可用粒子数（≥0）
     */
    fun available(frameMs: Double, capacity: Int, lowEnd: Int): Int {
        val upper = capacity.coerceAtLeast(0)
        val lower = lowEnd.coerceIn(0, upper)
        if (!frameMs.isFinite() || frameMs <= 0.0) return upper
        return when {
            frameMs <= FAST_MS -> upper
            frameMs <= SLOW_MS -> ((upper + lower) / 2.0).toInt().coerceIn(lower, upper)
            else -> lower
        }
    }
}
