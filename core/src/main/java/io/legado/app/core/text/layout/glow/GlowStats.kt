package io.legado.app.core.text.layout.glow

/**
 * 辉光一趟使用的计数回放：级数、clamped / truncated 次数、总半径、各级权重、
 * 合成后平均通道值。统计只读结果，不回写规格 / 塔 / 权重；口径与同系件一致。
 *
 * @property levelCount 纳入层级数。
 * @property clampedCount 规格被钳制过的次数（单页快照为 0 或 1）。
 * @property truncatedCount 塔被屏幕尺寸截断过的次数（单页快照为 0 或 1）。
 * @property totalRadiusPx 各级半径之和（px）。
 * @property weights 各级叠加权重快照。
 * @property meanChannel 合成色 R/G/B 三通道算术平均（0..255）；无合成色记 0.0。
 */
data class GlowStats(
    val levelCount: Int,
    val clampedCount: Int,
    val truncatedCount: Int,
    val totalRadiusPx: Int,
    val weights: List<Double>,
    val meanChannel: Double,
) {

    companion object {

        /**
         * 由规格、塔、权重与合成色拼单页快照。缺件不抛：规格缺则 clamped 记 0，
         * 塔缺则层级 / 截断 / 总半径记 0，合成色缺则平均通道记 0.0。
         */
        fun from(
            spec: GlowSpec?,
            tower: GlowTowerResult?,
            weights: List<Double>,
            compositeArgb: Int?,
        ): GlowStats {
            val levels = tower?.levels.orEmpty()
            return GlowStats(
                levelCount = levels.size,
                clampedCount = if (spec?.clamped == true) 1 else 0,
                truncatedCount = if (tower?.truncated == true) 1 else 0,
                totalRadiusPx = levels.sumOf { it.radiusPx },
                weights = weights.toList(),
                meanChannel = compositeArgb?.let { meanRgb(it) } ?: 0.0,
            )
        }

        /**
         * 汇总一批快照：两类次数与总半径累加；级数与平均通道取各页算术平均；
         * 权重按位对齐平均（长度不齐缺位记 0）。空列表记全零，不除零、不抛。
         */
        fun summarize(pages: List<GlowStats>): GlowStats {
            if (pages.isEmpty()) {
                return GlowStats(0, 0, 0, 0, emptyList(), 0.0)
            }
            val maxWeightLen = pages.maxOf { it.weights.size }
            val averagedWeights = (0 until maxWeightLen).map { i ->
                pages.map { it.weights.getOrElse(i) { 0.0 } }.average()
            }
            return GlowStats(
                levelCount = pages.map { it.levelCount }.average().toInt(),
                clampedCount = pages.sumOf { it.clampedCount },
                truncatedCount = pages.sumOf { it.truncatedCount },
                totalRadiusPx = pages.sumOf { it.totalRadiusPx },
                weights = averagedWeights,
                meanChannel = pages.map { it.meanChannel }.average(),
            )
        }

        /** 合成色 R/G/B 三通道算术平均（0..255），alpha 不计入亮度通道。 */
        private fun meanRgb(argb: Int): Double {
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            return (r + g + b) / 3.0
        }
    }
}
