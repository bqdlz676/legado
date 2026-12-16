package io.legado.app.core.text.layout.search

import kotlin.math.max

/** 命中所在版面位置：标题权重最高，首段次之，正文最低。 */
enum class HitZone { TITLE, FIRST_PARAGRAPH, BODY }

/** 一条原始命中：章号、章内偏移、位置、词、命中段长、全书词频（df）。 */
data class RankHit(
    val chapterIndex: Int,
    val charOffset: Int,
    val zone: HitZone,
    val term: String,
    val segmentLength: Int,
    val documentFrequency: Int,
)

/** 打分后的命中：保留原始字段与算定分数。 */
data class RankedHit(
    val hit: RankHit,
    val score: Double,
)

/** 排序结果：排序表 + 因打分而换位的条数。 */
data class RankResult(
    val hits: List<RankedHit>,
    val scoreMoved: Int,
)

object Rank {

    private const val TITLE_WEIGHT = 3.0
    private const val FIRST_WEIGHT = 2.0
    private const val BODY_WEIGHT = 1.0

    fun rank(hits: List<RankHit>, query: QueryResult): RankResult {
        if (query.emptyQuery || query.terms.isEmpty()) return RankResult(emptyList(), scoreMoved = 0)
        val wanted = query.terms.toSet()
        val matched = hits.filter { it.term in wanted }

        val scored = matched.map { RankedHit(it, score(it)) }
        // 稳定排序：同分先按章号、再按字偏移升序，不许落到哈希序上跳。
        val sorted = scored.sortedWith(
            compareByDescending<RankedHit> { it.score }
                .thenBy { it.hit.chapterIndex }
                .thenBy { it.hit.charOffset },
        )
        return RankResult(hits = sorted, scoreMoved = countMoved(scored, sorted))
    }

    private fun score(hit: RankHit): Double {
        val position = when (hit.zone) {
            HitZone.TITLE -> TITLE_WEIGHT
            HitZone.FIRST_PARAGRAPH -> FIRST_WEIGHT
            HitZone.BODY -> BODY_WEIGHT
        }
        // 稀有权重：全书出现越少分越高，df 以 1/(1+df) 收口，恒落在 (0,1]。
        val rarity = 1.0 / (1.0 + max(0, hit.documentFrequency))
        // 长度惩罚：命中段越长分越低，防长段刷分霸屏。
        val lengthPenalty = 1.0 / (1.0 + max(0, hit.segmentLength) / 10.0)
        return position * (1.0 + rarity) * lengthPenalty
    }

    /** 换位计数：原始位次与排序后位次不一致即记一次；稳定排序下同分不换位。 */
    private fun countMoved(original: List<RankedHit>, sorted: List<RankedHit>): Int {
        if (original.size <= 1) return 0
        val positionOf = sorted.withIndex().associate { it.value to it.index }
        var moved = 0
        original.forEachIndexed { i, h -> if (positionOf[h] != i) moved += 1 }
        return moved
    }
}
