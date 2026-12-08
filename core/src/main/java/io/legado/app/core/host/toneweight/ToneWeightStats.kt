package io.legado.app.core.host.toneweight

/**
 * 双权重排序汇总注记（toneweight Stats）。
 *
 * Stats 汇总榜单均分、平均贡献段占比与入选剔除计数，不改写排序结果；
 * 空榜单各指标记 0，保证返回确定对象。
 */

/**
 * 排序汇总结果。
 *
 * @param schemeLabel 使用方案名
 * @param acceptedCount 进入排序的候选数
 * @param rejectedCount 被剔除候选数
 * @param topCount 实际上榜条数
 * @param averageScore 上榜平均分 0..1
 * @param averageBrightnessShare 上榜平均音色段占比
 * @param averageWoodShare 上榜平均耗木段占比
 * @param topId 榜首候选标识，无上榜时为空串
 */
data class ToneWeightSummary(
    val schemeLabel: String,
    val acceptedCount: Int,
    val rejectedCount: Int,
    val topCount: Int,
    val averageScore: Double,
    val averageBrightnessShare: Double,
    val averageWoodShare: Double,
    val topId: String,
    val topBand: String,
    val topScoreGap: Double,
    val bandCounts: Map<String, Int>,
    val dominanceCounts: Map<String, Int>
)

/** 排序汇总入口。 */
class ToneWeightStats {

    /** 入选率：通过校验进入榜单的条数占总候选比；无候选返回 0。 */
    fun acceptanceRate(result: ToneWeightResult): Double {
        val total = result.entries.size + result.rejected.size
        if (total == 0) {
            return 0.0
        }
        return result.entries.size.toDouble() / total
    }

    /**
     * 上榜平均分。
     *
     * 分母为上榜条数；空榜单返回 0，防除零。
     * 为什么只算上榜不算全量：注记面向选型决策，榜单外候选不参与均分。
     */
    fun averageScore(result: ToneWeightResult): Double {
        if (result.entries.isEmpty()) {
            return 0.0
        }
        val total = result.entries.sumOf { it.score }
        return total / result.entries.size
    }

    /** 上榜平均音色段占比；空榜单返回 0。 */
    fun averageBrightnessShare(result: ToneWeightResult): Double {
        if (result.entries.isEmpty()) {
            return 0.0
        }
        val total = result.entries.sumOf { it.brightnessShare }
        return total / result.entries.size
    }

    /** 上榜平均耗木段占比；空榜单返回 0。 */
    fun averageWoodShare(result: ToneWeightResult): Double {
        if (result.entries.isEmpty()) {
            return 0.0
        }
        val total = result.entries.sumOf { it.woodShare }
        return total / result.entries.size
    }

    /** 榜首标识；榜单为空返回空串而不是 null。 */
    fun topId(result: ToneWeightResult): String {
        return result.entries.firstOrNull()?.id ?: ""
    }

    /** 方案权重一句话说明：取自方案枚举描述，注记直接引用。 */
    fun schemeDescription(result: ToneWeightResult): String {
        return result.scheme.description
    }

    /**
     * 榜单总分离散度：最高分与最低分之差。
     *
     * 离散度大说明候选档次拉开，榜单区分度高；离散度小说明候选接近。
     * 空榜单返回 0，防除零之外也避免无意义极值。
     */
    fun scoreSpread(result: ToneWeightResult): Double {
        if (result.entries.isEmpty()) {
            return 0.0
        }
        val high = result.entries.maxOf { it.score }
        val low = result.entries.minOf { it.score }
        return high - low
    }

    /** 榜单分数档位分布：按优 / 良 / 普通计数；分布供选型复核候选集中在哪个档次，而不只是看均分。 */
    fun bandCounts(result: ToneWeightResult, host: ToneWeightHost): Map<String, Int> {
        val counts = linkedMapOf<String, Int>()
        for (entry in result.entries) {
            val band = host.scoreBand(entry.score)
            counts[band] = (counts[band] ?: 0) + 1
        }
        return counts
    }

    /** 榜单主导段分布：音色主导 / 省木主导 / 均衡 / 无主导；分布指明复核方向是亮度还是省木余量。 */
    fun dominanceCounts(result: ToneWeightResult, host: ToneWeightHost): Map<String, Int> {
        val counts = linkedMapOf<String, Int>()
        for (entry in result.entries) {
            val label = host.dominanceLabel(entry)
            counts[label] = (counts[label] ?: 0) + 1
        }
        return counts
    }

    /** 榜首档位；无上榜返回“普通”兜底文字。 */
    fun topBand(result: ToneWeightResult, host: ToneWeightHost): String {
        val top = result.entries.firstOrNull() ?: return "普通"
        return host.scoreBand(top.score)
    }

    /**
     * 一次性产出汇总注记。
     *
     * 入选计数 = 上榜数 + 剔除数之外的通过数；这里以榜单长度与剔除名单分别记账，
     * 便于看出有多少候选通过校验但未进 TopK。
     */
    fun summarize(result: ToneWeightResult): ToneWeightSummary {
        val host = ToneWeightHost()
        val avgScore = averageScore(result)
        val avgBright = averageBrightnessShare(result)
        val avgWood = averageWoodShare(result)
        return ToneWeightSummary(
            schemeLabel = result.scheme.label,
            acceptedCount = result.entries.size,
            rejectedCount = result.rejected.size,
            topCount = result.entries.size,
            averageScore = avgScore,
            averageBrightnessShare = avgBright,
            averageWoodShare = avgWood,
            topId = topId(result),
            topBand = topBand(result, host),
            topScoreGap = host.topScoreGap(result),
            bandCounts = bandCounts(result, host),
            dominanceCounts = dominanceCounts(result, host)
        )
    }
}
