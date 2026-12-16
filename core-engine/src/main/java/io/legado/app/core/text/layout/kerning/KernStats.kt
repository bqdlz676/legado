package io.legado.app.core.text.layout.kerning

/**
 * 字对间距统计只读快照（不可变）。
 *
 * @param charCount 原行字数。
 * @param pairCount 相邻字对数 = 字数 − 1。
 * @param clampedCount 表项比越界被钳制的字对数（回源 [PairTable]）。
 * @param fallbackCount 未登记回落 0 的字对数。
 * @param excessCount 换算缝超最大绝对缝被钳制的字对数（回源 [KernScale]）。
 * @param overlapCount 负缝过大被钳到 −1/4 宽的字对数。
 * @param totalGapPx 逐对缝宽之和。
 * @param avgGapPx 平均缝宽；无字对为 0。
 * @param maxPositiveGapPx 最大正缝；无正缝为 0。
 * @param maxNegativeGapPx 最大负缝（取最负值）；无负缝为 0。
 */
data class KernStatsSnapshot(
    val charCount: Int,
    val pairCount: Int,
    val clampedCount: Int,
    val fallbackCount: Int,
    val excessCount: Int,
    val overlapCount: Int,
    val totalGapPx: Double,
    val avgGapPx: Double,
    val maxPositiveGapPx: Double,
    val maxNegativeGapPx: Double,
)

/**
 * 间距统计收口：从逐对间隙与缩放快照出只读快照。
 *
 * 为什么统计与裁决分离：查表、缩放、叠字钳制各有产出入口，分散自报会让口径漂移；
 * 单一装配点汇总，对外只暴露快照，调试与回执不得就地改计数。
 */
object KernStats {

    /**
     * 汇总统计。
     *
     * @param result 逐对间隙结果。
     * @param scaled 整表缩放快照；未走缩放流程可传 null，clamped / excess 计 0。
     */
    fun assemble(result: ApplyResult, scaled: ScaledResult? = null): KernStatsSnapshot {
        val gaps = result.gaps
        val total = gaps.sumOf { it.gapPx }
        val pairCount = gaps.size
        val positives = gaps.filter { it.gapPx > 0 }.map { it.gapPx }
        val negatives = gaps.filter { it.gapPx < 0 }.map { it.gapPx }
        return KernStatsSnapshot(
            charCount = result.charCount,
            pairCount = pairCount,
            clampedCount = scaled?.entries?.count { it.clamped } ?: 0,
            fallbackCount = gaps.count { it.fallback },
            excessCount = scaled?.entries?.count { it.excess } ?: 0,
            overlapCount = gaps.count { it.overlap },
            totalGapPx = total,
            avgGapPx = if (pairCount == 0) 0.0 else total / pairCount,
            maxPositiveGapPx = positives.maxOrNull() ?: 0.0,
            maxNegativeGapPx = negatives.minOrNull() ?: 0.0,
        )
    }
}
