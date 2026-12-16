package io.legado.app.core.text.layout.texture

import kotlin.math.abs

/**
 * 一趟质感场的计数回放：层数、clamped / truncated 次数、采样值均值与绝对值均值、
 * 最大绝对值、各 kind 出现次数。统计只读结果，不回写层规格或叠加回执。
 *
 * 〔均值口径〕算术均值；正负颗粒不互抵时看绝对值均值。空样本记 0.0，不除零、不抛。
 * 〔截断口径〕truncatedCount 记被上限截掉的层数，不是截断事件布尔；未截为 0。
 */
data class TextureStats(
    val layerCount: Int,
    val clampedCount: Int,
    val truncatedCount: Int,
    val meanValue: Double,
    val meanAbsValue: Double,
    val maxAbsValue: Double,
    val kindCounts: Map<TextureKind, Int>,
) {

    companion object {

        /**
         * 由层列表、采样样本与截断层数拼统计快照。
         *
         * @param layers 参与本趟的层（截断前的完整列表，kind 计数按全表统计）。
         * @param samples 本趟采样标量；空表均值 / 极值记 0.0。
         * @param droppedCount 叠加时被上限截掉的层数。
         */
        fun from(
            layers: List<TextureLayer>,
            samples: List<Double>,
            droppedCount: Int,
        ): TextureStats {
            val clampedCount = layers.count { it.clamped }
            val meanValue = if (samples.isEmpty()) 0.0 else samples.sum() / samples.size
            val meanAbsValue = if (samples.isEmpty()) {
                0.0
            } else {
                samples.sumOf { abs(it) } / samples.size
            }
            val maxAbsValue = if (samples.isEmpty()) 0.0 else samples.maxOf { abs(it) }
            val kindCounts = layers.groupingBy { it.kind }.eachCount()

            return TextureStats(
                layerCount = layers.size,
                clampedCount = clampedCount,
                truncatedCount = droppedCount.coerceAtLeast(0),
                meanValue = meanValue,
                meanAbsValue = meanAbsValue,
                maxAbsValue = maxAbsValue,
                kindCounts = kindCounts,
            )
        }
    }
}
