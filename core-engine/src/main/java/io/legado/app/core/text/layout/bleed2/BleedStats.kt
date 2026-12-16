package io.legado.app.core.text.layout.bleed2

/**
 * 一帧墨洇对账统计：采样数、invalid / clamped / capped / invisible / normalized /
 * assumed / smear / clean 次数、平均 / 最大半径、被压上限次数、平均长短轴比。
 *
 * 口径：只读快照；均值在本帧采样上算，空采样记 0.0 不除零；标记次数由接线层把
 * 参数 / 半径 / 走向 / 收敛四段留痕汇总后传入，本类不扫全量历史。
 */
data class BleedStats(
    val totalCount: Int,
    val invalidCount: Int,
    val clampedCount: Int,
    val cappedCount: Int,
    val invisibleCount: Int,
    val normalizedCount: Int,
    val assumedCount: Int,
    val smearCount: Int,
    val cleanCount: Int,
    val averageRadiusPx: Double,
    val maxRadiusPx: Double,
    val averageAxisRatio: Double,
) {
    companion object {
        /** 空统计：全零，避免 0 被误读成「跑过一趟但没残余」。 */
        val Empty: BleedStats = BleedStats(0, 0, 0, 0, 0, 0, 0, 0, 0, 0.0, 0.0, 0.0)

        /**
         * @param samples 本帧逐份采样（半径 / 长短轴）。
         * @param invalidCount 非法输入累计次数。
         * @param clampedCount 钳制累计次数。
         * @param cappedCount 半径被压上限累计次数。
         * @param invisibleCount 半径小于不可辨阈值累计次数。
         * @param normalizedCount 走向归一合法累计次数。
         * @param assumedCount 兜底取值累计次数。
         * @param smearCount 间隙不足标糊累计次数。
         * @param cleanCount 不糊累计次数。
         */
        fun of(
            samples: List<BleedSample>,
            invalidCount: Int,
            clampedCount: Int,
            cappedCount: Int,
            invisibleCount: Int,
            normalizedCount: Int,
            assumedCount: Int,
            smearCount: Int,
            cleanCount: Int,
        ): BleedStats {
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
            val ratios = samples
                .filter { it.shortAxisPx > 0.0 }
                .map { it.longAxisPx / it.shortAxisPx }
            val averageRatio = if (ratios.isEmpty()) 0.0 else ratios.sum() / ratios.size

            return BleedStats(
                totalCount = samples.size,
                invalidCount = invalidCount,
                clampedCount = clampedCount,
                cappedCount = cappedCount,
                invisibleCount = invisibleCount,
                normalizedCount = normalizedCount,
                assumedCount = assumedCount,
                smearCount = smearCount,
                cleanCount = cleanCount,
                averageRadiusPx = averageRadius,
                maxRadiusPx = maxRadius,
                averageAxisRatio = averageRatio,
            )
        }
    }
}

/**
 * 单条墨洇本帧采样：半径与椭圆两轴。
 *
 * @param radiusPx 洇散半径（坐标单位）。
 * @param longAxisPx 沿纤维方向的长轴半径。
 * @param shortAxisPx 垂直纤维方向的短轴半径。
 */
data class BleedSample(
    val radiusPx: Double,
    val longAxisPx: Double,
    val shortAxisPx: Double,
)
