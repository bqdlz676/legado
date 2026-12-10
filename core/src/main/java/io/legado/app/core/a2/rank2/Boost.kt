package io.legado.app.core.a2.rank2

/**
 * 一路融合信号。
 *
 * @param score 该路得分；负值按 0 计，融合只汇总正向信号
 * @param weight 该路权重；负值按 0 计
 */
data class BoostChannel(val score: Double, val weight: Double)

/**
 * 多路加权融合结果快照。
 *
 * @param score 归一权重加权求和后的得分；超上限被截到上限
 * @param capped 融合分超过上限时置 true
 * @param invalid 权重和为 0 时置 true，退回各路均分兜底
 * @param channelCount 参与融合的路数
 */
data class BoostResult(
    val score: Double,
    val capped: Boolean,
    val invalid: Boolean,
    val channelCount: Int,
)

/**
 * 多路分数加权融合：权重先归一到和为 1，再与各路得分相乘相加。
 *
 * 为什么归一后再相加：各路权重口径可能不同（点击量、文本相关度），不归一会让
 * 权重大的一路压过其余信号；归一保证融合分可在同口径候选间横向比较。
 */
object RankBoost {

    /**
     * @param channels 各路信号；空表判 invalid 返 0 分
     * @param upperBound 融合分上限；≤0 视为不设上限
     */
    fun boost(channels: List<BoostChannel>, upperBound: Double): BoostResult {
        val n = channels.size
        if (n == 0) {
            return BoostResult(score = 0.0, capped = false, invalid = true, channelCount = 0)
        }
        val weights = channels.map { if (it.weight < 0.0) 0.0 else it.weight }
        val totalWeight = weights.sum()
        val invalid = totalWeight == 0.0
        var fused = 0.0
        for (i in 0 until n) {
            val w = if (invalid) 1.0 / n else weights[i] / totalWeight
            val s = if (channels[i].score < 0.0) 0.0 else channels[i].score
            fused += w * s
        }
        if (upperBound > 0.0 && fused > upperBound) {
            return BoostResult(score = upperBound, capped = true, invalid = invalid, channelCount = n)
        }
        return BoostResult(score = fused, capped = false, invalid = invalid, channelCount = n)
    }
}
