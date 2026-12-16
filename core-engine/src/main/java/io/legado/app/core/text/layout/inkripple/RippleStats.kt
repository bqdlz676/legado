package io.legado.app.core.text.layout.inkripple

/**
 * 一帧波纹统计：活跃数、invalid / clamped / capped 次数、平均 / 最大半径、
 * 平均不透明度、反射环总数。
 *
 * 口径：均值只在本帧采样上算；空采样记 0.0，不除零；次数由接线层把播种 / 曲线 /
 * 反射三段的标记汇总后传入，本类不自行扫全量历史。
 */
data class RippleStats(
    val aliveCount: Int,
    val invalidCount: Int,
    val clampedCount: Int,
    val cappedCount: Int,
    val averageRadiusPx: Double,
    val maxRadiusPx: Double,
    val averageAlpha: Double,
    val reflectedRings: Int,
) {
    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但没残余」。 */
        val Empty: RippleStats = RippleStats(0, 0, 0, 0, 0.0, 0.0, 0.0, 0)

        /**
         * 由存活快照与本帧采样对账；不复制列表，只累加计数与均值。
         *
         * @param alive 本帧存活波纹。
         * @param samples 存活波纹逐份采样（半径 / 不透明度 / 反射环数）。
         * @param invalidCount 非法波纹累计次数。
         * @param clampedCount 参数 / 出生前钳制累计次数。
         * @param cappedCount 镜像超上限累计次数。
         */
        fun of(
            alive: List<Ripple>,
            samples: List<RippleSample>,
            invalidCount: Int,
            clampedCount: Int,
            cappedCount: Int,
        ): RippleStats {
            val averageRadius = if (samples.isEmpty()) {
                0.0
            } else {
                samples.sumOf { it.radiusPx } / samples.size
            }
            val maxRadius = if (samples.isEmpty()) {
                0.0
            } else {
                samples.maxOf { it.radiusPx }
            }
            val averageAlpha = if (samples.isEmpty()) {
                0.0
            } else {
                samples.sumOf { it.alpha } / samples.size
            }
            val rings = samples.sumOf { it.ringCount }
            return RippleStats(
                aliveCount = alive.size,
                invalidCount = invalidCount,
                clampedCount = clampedCount,
                cappedCount = cappedCount,
                averageRadiusPx = averageRadius,
                maxRadiusPx = maxRadius,
                averageAlpha = averageAlpha,
                reflectedRings = rings,
            )
        }
    }
}

/**
 * 单条波纹本帧采样：半径 / 不透明度 / 反射后可见环数。
 *
 * @param radiusPx 当前半径（坐标单位）。
 * @param alpha 不透明度 0..1。
 * @param ringCount 反射后可见环总数（含原环）。
 */
data class RippleSample(
    val radiusPx: Double,
    val alpha: Double,
    val ringCount: Int,
)
