package io.legado.app.core.text.layout.inkburst

import kotlin.math.hypot

/**
 * 一帧墨爆统计：存活数、本帧回收数、invalid / clamped / culled 次数、平均 age、平均速度。
 *
 * 口径：平均 age 与平均速度只在存活列表上算；空列表记 0.0，不除零。
 * 次数由接线层把播种 / 推进 / 回收三段的标记汇总后传入，本类不自行扫全量历史。
 *
 * @param aliveCount 当前存活粒子数。
 * @param recycledCount 本帧出界 / 到寿 / 非法回收数。
 * @param invalidCount 寿命 ≤0 的非法粒子累计次数。
 * @param clampedCount 参数越界被钳制的累计次数。
 * @param culledCount 超容量按 age 淘汰的累计次数。
 * @param averageAgeMs 存活粒子平均已耗寿命（毫秒）。
 * @param averageSpeed 存活粒子平均速率（坐标单位 / 毫秒）。
 */
data class BurstStats(
    val aliveCount: Int,
    val recycledCount: Int,
    val invalidCount: Int,
    val clampedCount: Int,
    val culledCount: Int,
    val averageAgeMs: Double,
    val averageSpeed: Double,
) {
    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但没残余」。 */
        val Empty: BurstStats = BurstStats(0, 0, 0, 0, 0, 0.0, 0.0)

        /**
         * 由存活快照与三段计数汇总；不复制列表，只累加计数与均值。
         *
         * @param alive 留存的存活粒子。
         * @param recycledCount 本帧回收数。
         * @param invalidCount 非法粒子累计次数。
         * @param clampedCount 钳制累计次数。
         * @param culledCount 淘汰累计次数。
         */
        fun of(
            alive: List<InkParticle>,
            recycledCount: Int,
            invalidCount: Int,
            clampedCount: Int,
            culledCount: Int,
        ): BurstStats {
            val averageAge = if (alive.isEmpty()) {
                0.0
            } else {
                alive.sumOf { it.ageMs.toDouble() } / alive.size
            }
            val averageSpeed = if (alive.isEmpty()) {
                0.0
            } else {
                alive.sumOf { hypot(it.vx, it.vy) } / alive.size
            }
            return BurstStats(
                aliveCount = alive.size,
                recycledCount = recycledCount,
                invalidCount = invalidCount,
                clampedCount = clampedCount,
                culledCount = culledCount,
                averageAgeMs = averageAge,
                averageSpeed = averageSpeed,
            )
        }
    }
}
