package io.legado.app.core.text.layout.search

/** 检索来源：全文 / 目录 / 批注。目录命中少而准，加权高于全文；批注权重略低。 */
enum class SourceKind(val weight: Double) {
    FULL_TEXT(1.0),
    TOC(1.2),
    NOTE(0.9),
}

/** 一条待融合命中：章号 + 字偏移为去重键，分数为来源内原始分。 */
data class FusionHit(
    val chapterIndex: Int,
    val charOffset: Int,
    val source: SourceKind,
    val score: Double,
)

/** 融合结果：交错后的命中表、去重丢弃数与三源标记。 */
data class FusionResult(
    val hits: List<FusionHit>,
    val mergedCount: Int,
    val interleaved: Boolean,
    val noSource: Boolean,
)

object Fusion {

    fun fuse(sources: Map<SourceKind, List<FusionHit>>): FusionResult {
        val nonEmpty = sources.filterValues { it.isNotEmpty() }
        if (nonEmpty.isEmpty()) {
            return FusionResult(emptyList(), mergedCount = 0, interleaved = false, noSource = true)
        }

        // 去重：同章号 + 偏移取加权最高分；重复条目丢弃数计入 mergedCount。
        val best = LinkedHashMap<String, FusionHit>()
        var merged = 0
        sources.forEach { (kind, list) ->
            list.forEach { hit ->
                val key = "${hit.chapterIndex}:${hit.charOffset}"
                val weighted = hit.copy(score = hit.score * kind.weight)
                val prev = best[key]
                if (prev == null) {
                    best[key] = weighted
                } else {
                    merged += 1
                    if (weighted.score > prev.score) best[key] = weighted
                }
            }
        }

        val bySource = SourceKind.values().map { kind ->
            kind to best.values.filter { it.source == kind }
        }.filter { it.second.isNotEmpty() }

        // 多源才交错：轮询取条，保证每个非空源都能出现在前几屏，不被单源垄断。
        val interleaved = bySource.size > 1
        val mergedHits = if (interleaved) roundRobin(bySource) else bySource.single().second

        return FusionResult(
            hits = mergedHits,
            mergedCount = merged,
            interleaved = interleaved,
            noSource = false,
        )
    }

    /** 轮询交错：每轮从各源各取一条，直到所有队列耗尽。 */
    private fun roundRobin(groups: List<Pair<SourceKind, List<FusionHit>>>): List<FusionHit> {
        val queues = groups.map { it.second.toMutableList() }
        val out = mutableListOf<FusionHit>()
        var progressed = true
        while (progressed) {
            progressed = false
            queues.forEach { q ->
                if (q.isNotEmpty()) {
                    out += q.removeAt(0)
                    progressed = true
                }
            }
        }
        return out
    }
}
