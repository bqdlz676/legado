package io.legado.app.core.host.liquorweight

import kotlin.math.max
import kotlin.math.min

/**
 * 双权重排序汇总：累计排序批次、入榜/被拒分布、方案使用次数、平均总分、最佳条目与档位分布。
 *
 * 为什么独立成类：Host 保持单次排序纯状态，跨批次累计由 Stats 持有；
 * 清统计不影响下一次排序。内存纯累计，不做 IO，不读时钟。
 */
class LiquorweightStats {

    /** 累计 rank 批次条数（按结果计，不按条目计）。 */
    var eventTotal: Int = 0
        private set

    /** 累计入榜条目数。 */
    var rankedCount: Int = 0
        private set

    /** 累计被拒条目数。 */
    var rejectedCount: Int = 0
        private set

    /** 各权重方案使用次数；用于回看这批点评偏汤色还是偏均衡。 */
    private val schemeCounts: MutableMap<WeightScheme, Int> = mutableMapOf()

    /** 入榜条目总分累计，用于求均值；被拒条目无总分，不计入。 */
    private var scoreSum: Double = 0.0

    /** 入榜条目最高分累计口径下的最佳条目 id；无入榜记录为空串。 */
    var bestEntryId: String = ""
        private set

    /** 历次最佳总分；无入榜记录为 0.0。 */
    var bestScore: Double = 0.0
        private set

    /** 入榜条目最低总分；无入榜记录为 0.0。 */
    private var scoreMin: Double = 0.0

    /** 入榜条目最高总分；无入榜记录为 0.0。 */
    private var scoreMax: Double = 0.0

    /** 各档位计数：优/良/中/弱分布。 */
    private val bandCounts: MutableMap<ScoreBand, Int> = mutableMapOf()

    /** 各主导维度计数：汤色/耐泡/均衡。 */
    private val leadCounts: MutableMap<String, Int> = mutableMapOf()

    /** 头名 id 出现次数：回看哪款茶反复居首。 */
    private val winnerCounts: MutableMap<String, Int> = mutableMapOf()

    /** 各方案入榜条目累计，用于分方案求均值。 */
    private val schemeEntryCounts: MutableMap<WeightScheme, Int> = mutableMapOf()

    /** 各方案总分累计，与条目数配对求均值。 */
    private val schemeScoreSums: MutableMap<WeightScheme, Double> = mutableMapOf()

    private val hostProbe = LiquorweightHost()

    /**
     * 记录一批排序结果。重复 record 同批会重复计数，本类不做指纹去重；
     * 跨批次同值条目本就应当分别计入。
     */
    fun record(result: WeightResult) {
        eventTotal += 1
        schemeCounts[result.scheme] = (schemeCounts[result.scheme] ?: 0) + 1
        rankedCount += result.ranked.size
        rejectedCount += result.rejected.size
        for (w in result.ranked) {
            scoreSum += w.score
            schemeEntryCounts[result.scheme] = (schemeEntryCounts[result.scheme] ?: 0) + 1
            schemeScoreSums[result.scheme] = (schemeScoreSums[result.scheme] ?: 0.0) + w.score
            scoreMin = if (scoreMin == 0.0) w.score else min(scoreMin, w.score)
            scoreMax = if (scoreMax == 0.0) w.score else max(scoreMax, w.score)
            bandCounts[w.band] = (bandCounts[w.band] ?: 0) + 1
            val lead = hostProbe.leadingDimension(w)
            leadCounts[lead] = (leadCounts[lead] ?: 0) + 1
        }
        if (result.ranked.isNotEmpty()) {
            val top = result.ranked.first()
            winnerCounts[top.entry.id] = (winnerCounts[top.entry.id] ?: 0) + 1
            if (top.score > bestScore) {
                bestScore = top.score
                bestEntryId = top.entry.id
            }
        }
    }

    /** 批量记录：与逐条 record 口径一致，省去调用方循环。 */
    fun recordBatch(results: List<WeightResult>) {
        for (result in results) record(result)
    }

    /** 入榜条目平均总分；无入榜记录返回 0.0，不返 null、不抛除零异常。 */
    fun averageScore(): Double = if (rankedCount == 0) 0.0 else scoreSum / rankedCount

    /** 某方案被使用批次；未出现返回 0。 */
    fun countOfScheme(scheme: WeightScheme): Int = schemeCounts[scheme] ?: 0

    /** 某档位出现条目数；未出现返回 0。 */
    fun countOfBand(band: ScoreBand): Int = bandCounts[band] ?: 0

    /** 某主导维度出现条目数；未出现返回 0。 */
    fun countOfLead(lead: String): Int = leadCounts[lead] ?: 0

    /** 某条目当过头名的批次次数；未出现返回 0。 */
    fun winnerTimes(entryId: String): Int = winnerCounts[entryId] ?: 0

    /** 某方案下入榜条目平均总分；该方案无记录返回 0.0。 */
    fun averageOfScheme(scheme: WeightScheme): Double {
        val count = schemeEntryCounts[scheme] ?: return 0.0
        val sum = schemeScoreSums[scheme] ?: 0.0
        return sum / count
    }

    /** 反复居首的条目 id；并列取首个记录者；无记录返回空串。 */
    fun mostFrequentWinner(): String {
        if (winnerCounts.isEmpty()) return ""
        return winnerCounts.entries.maxByOrNull { it.value }?.key ?: ""
    }

    /** 入榜占比：0.0–1.0；空记录为 0.0。 */
    fun acceptedRatio(): Double {
        val total = rankedCount + rejectedCount
        return if (total == 0) 0.0 else rankedCount.toDouble() / total
    }

    /** 入榜条目总分跨度：最高减最低；不足两条为 0.0。 */
    fun scoreSpread(): Double = if (rankedCount < 2) 0.0 else scoreMax - scoreMin

    /** 是否有过任何排序批次。 */
    fun hasRecords(): Boolean = eventTotal > 0

    /** 重置全部累计：开新一批点评前调用，避免跨批污染均值与最佳记录。 */
    fun reset() {
        eventTotal = 0
        rankedCount = 0
        rejectedCount = 0
        schemeCounts.clear()
        scoreSum = 0.0
        bestEntryId = ""
        bestScore = 0.0
        scoreMin = 0.0
        scoreMax = 0.0
        bandCounts.clear()
        leadCounts.clear()
        winnerCounts.clear()
        schemeEntryCounts.clear()
        schemeScoreSums.clear()
    }
}
