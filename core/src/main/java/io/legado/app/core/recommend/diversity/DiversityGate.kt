package io.legado.app.core.recommend.diversity

import io.legado.app.core.recommend.score.RecommendationScorer.ScoredCandidate

/**
 * 多样性限流闸：同作者 / 同标签 / 同系列在推荐位扎堆会挤掉其他口味，本件按维度给每类一个上限，
 * 超限条目转入保留清单而不是直接丢弃，由接线层决定是否二次召回。
 *
 * 为什么需要它：打分排序只看单条得分，天然倾向把高分同类书连续推上首屏；没有多样性闸，一屏可能
 * 全是同一作者或同一标签。本件纯 JVM 纯函数：不持有可变状态（计数在单次调用内局部构建）、不读
 * 时钟 / 存储、不 import 平台与 ui 包；输入顺序即排名序，超限不打乱既有名次。
 *
 * 〔口径〕
 * - 某维度上限 ≤0 表示该维度不限流；空白作者 / 系列不计入计数。
 * - 判定顺序固定：作者 → 标签 → 系列；命中第一个超限维度即记对应理由，不再累加计数。
 * - 确定性：同入参两次调用，保留 / 转入清单与理由逐字段一致。
 */
object DiversityGate {

    /** 默认同作者上限：兜底一屏最多两本同作者，留出其他口味位置。 */
    const val DEFAULT_PER_AUTHOR: Int = 2

    /** 默认同标签上限：兜底一屏最多两本同标签。 */
    const val DEFAULT_PER_TAG: Int = 2

    /** 默认同系列上限：系列连续性强，首屏只放一卷，避免整屏续作堆叠。 */
    const val DEFAULT_PER_SERIES: Int = 1

    /** 限流上限（不可变）；任一上限 ≤0 表示该维度不限流。 */
    data class DiversityCaps(
        val perAuthor: Int = DEFAULT_PER_AUTHOR,
        val perTag: Int = DEFAULT_PER_TAG,
        val perSeries: Int = DEFAULT_PER_SERIES,
    )

    /** 限流理由：命中哪一类维度的上限。 */
    enum class DiversityReason {
        AUTHOR_CAP,
        TAG_CAP,
        SERIES_CAP,
    }

    /** 闸门结果：[kept] 通过限流的有序条目；[heldBack] 超限转入清单；[heldReasons] 按 id 记理由。 */
    data class GateResult(
        val kept: List<ScoredCandidate>,
        val heldBack: List<ScoredCandidate>,
        val heldReasons: Map<String, DiversityReason>,
    )

    /**
     * 按上限过闸：逐条核对三维度计数，通过则累加，超限转入保留清单。
     *
     * @param scored 已打分排序的候选列表；顺序即推荐名次序。
     * @param caps 各维度上限；不传走默认上限。
     */
    fun apply(scored: List<ScoredCandidate>, caps: DiversityCaps = DiversityCaps()): GateResult {
        val authorCounts = HashMap<String, Int>()
        val tagCounts = HashMap<String, Int>()
        val seriesCounts = HashMap<String, Int>()
        val kept = mutableListOf<ScoredCandidate>()
        val heldBack = mutableListOf<ScoredCandidate>()
        val heldReasons = HashMap<String, DiversityReason>()

        for (item in scored) {
            val c = item.candidate
            val reason = when {
                capped(caps.perAuthor, authorCounts, normalize(c.author)) -> DiversityReason.AUTHOR_CAP
                c.tags.any { capped(caps.perTag, tagCounts, normalize(it)) } -> DiversityReason.TAG_CAP
                !c.seriesName.isNullOrBlank() &&
                    capped(caps.perSeries, seriesCounts, normalize(c.seriesName)) -> DiversityReason.SERIES_CAP
                else -> null
            }

            if (reason == null) {
                kept.add(item)
                authorCounts[normalize(c.author)] = (authorCounts[normalize(c.author)] ?: 0) + 1
                for (tag in c.tags) {
                    val key = normalize(tag)
                    tagCounts[key] = (tagCounts[key] ?: 0) + 1
                }
                if (!c.seriesName.isNullOrBlank()) {
                    val key = normalize(c.seriesName)
                    seriesCounts[key] = (seriesCounts[key] ?: 0) + 1
                }
            } else {
                heldBack.add(item)
                heldReasons[c.id] = reason
            }
        }

        return GateResult(kept = kept, heldBack = heldBack, heldReasons = heldReasons)
    }

    /** 该键当前计数是否已达上限；上限 ≤0 视为不限流，恒返回 false。 */
    private fun capped(cap: Int, counts: Map<String, Int>, key: String): Boolean {
        if (cap <= 0) return false
        if (key.isEmpty()) return false
        return (counts[key] ?: 0) >= cap
    }

    /** 归一化键：去首尾空白 + 转小写；中文不受小写影响。 */
    private fun normalize(raw: String): String = raw.trim().lowercase()
}
