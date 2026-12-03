package io.legado.app.core.text.layout.cooccur

import kotlin.math.ln

/**
 * 一章内一对实体的强度读数：最近距离权重为主，次数按对数累积。
 *
 * @property bestTier 最近一次共现的档位；章内无事件为 null（空索引兜底）。
 * @property bestWeight 最近档位对应权重（主权重）。
 * @property count 该对在本章的共现次数。
 * @property strength 强度 = 主权重 × (1 + ln(count))。
 */
data class PairStrength(
    val entityA: String,
    val entityB: String,
    val chapterIndex: Int,
    val bestTier: DistanceTier?,
    val bestWeight: Double,
    val count: Int,
    val strength: Double,
)

/**
 * 强度计算：章内多次共现，取最近距离权重为主，次数做对数累积。
 *
 * 为什么次数用对数而不是线性累加：第十次共现带来的边际确认远小于第一次，
 * 线性累加会让被反复刷屏的高频对拉满强度、真正稀有关联被淹没；ln 累积让
 * 高频对收敛——十次共现只把强度抬到约 3.3 倍单次，而不是十倍。
 */
class Strength(private val weight: DistanceWeight = DistanceWeight()) {

    /** 单章单对的一次共现事件；每条事件是两条提及及其判档结果。 */
    private data class Event(
        val tier: DistanceTier?,
        val w: Double,
    )

    /**
     * 全量汇总：按章分桶 → 章内规整配对 → 每对算一次强度。
     * 跨章不合并：一对在三章共现即三条章内读数，跨章归并由 [CooccurStats] 做。
     */
    fun summarize(mentions: List<MentionSpan>): List<PairStrength> {
        val byChapter = mentions.groupBy { it.chapterIndex }
        val out = mutableListOf<PairStrength>()
        for ((chapter, list) in byChapter) {
            out += summarizeChapter(chapter, list)
        }
        return out.sortedWith(
            compareByDescending<PairStrength> { it.strength }
                .thenBy { it.entityA }
                .thenBy { it.entityB },
        )
    }

    private fun summarizeChapter(chapter: Int, list: List<MentionSpan>): List<PairStrength> {
        val events = mutableMapOf<CooccurPair, MutableList<Event>>()
        for (i in list.indices) {
            for (j in i + 1 until list.size) {
                val a = list[i]
                val b = list[j]
                if (a.entityId == b.entityId) continue // 无自对：同一实体的两条提及不算关联
                val tier = weight.tierOf(a, b)
                val w = weight.weightOf(a, b)
                val pair = CooccurPair.of(a.entityId, b.entityId, chapter)
                events.getOrPut(pair) { mutableListOf() }.add(Event(tier, w))
            }
        }
        return events.map { (pair, evs) ->
            val best = evs.maxByOrNull { it.w }
            val count = evs.size
            val bestWeight = best?.w ?: 0.0
            PairStrength(
                entityA = pair.entityA,
                entityB = pair.entityB,
                chapterIndex = chapter,
                bestTier = best?.tier,
                bestWeight = bestWeight,
                count = count,
                strength = bestWeight * (1.0 + ln(count.toDouble())),
            )
        }
    }
}
