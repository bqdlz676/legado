package io.legado.app.core.lexicon.allusion

import io.legado.app.core.data.source.DegradationLog

/**
 * 检索门面：[AllusionIndex] 之上做命中归并与排序。
 *
 * 归并口径：命中按区间升序；互相重叠（半开区间相交）的典面并成一个 [AllusionMatch]，
 * 组内全部典面与条目原样保留，不互相压制——重叠可能是一典多面，也可能是相邻两典共用字位，
 * 压掉任一侧都会丢典故，故只合并展示区间，不做胜负裁决（先后次序归排序层 [AllusionRank]）。
 */
class AllusionLookup private constructor(private val index: AllusionIndex) {

    /** 一个归并后的典故匹配：合并区间 + 组内典面 + 排序后条目。 */
    data class AllusionMatch(
        val start: Int,
        val end: Int,
        val surfaces: List<String>,
        val allusions: List<Allusion>,
    )

    /**
     * 一串命中 → 归并后的匹配清单；未命中典面不进结果，归 [AllusionCoverage] 统计。
     * 区间倒置（start > end）的非法命中在此跳过，不抛。
     */
    fun lookup(hits: List<LemmaHit>): List<AllusionMatch> {
        val resolved = hits.mapNotNull { hit ->
            val allusions = index.allusionsOf(hit.surface)
            if (allusions.isEmpty() || hit.start > hit.end) null else hit to allusions
        }
        if (resolved.isEmpty()) return emptyList()

        val ordered = resolved.sortedWith(
            compareBy({ it.first.start }, { it.first.end }, { it.first.surface }),
        )

        val matches = mutableListOf<AllusionMatch>()
        var groupHits = mutableListOf<LemmaHit>()
        var groupAllusions = LinkedHashMap<String, Allusion>()
        var groupEnd = 0

        fun flush() {
            if (groupHits.isEmpty()) return
            val start = groupHits.minOf { it.start }
            val surfaces = groupHits.map { it.surface }.distinct()
            val candidates = groupAllusions.values.map { allusion ->
                AllusionRank.Candidate(
                    allusion = allusion,
                    surfaces = index.surfacesOf(allusion.id).filter { it in surfaces },
                )
            }
            matches.add(
                AllusionMatch(
                    start = start,
                    end = groupEnd,
                    surfaces = surfaces,
                    allusions = AllusionRank.rank(candidates).map { it.allusion },
                ),
            )
            groupHits = mutableListOf()
            groupAllusions = LinkedHashMap<String, Allusion>()
            groupEnd = 0
        }

        for ((hit, allusions) in ordered) {
            if (groupHits.isEmpty() || hit.start >= groupEnd) {
                flush()
            }
            groupHits.add(hit)
            allusions.forEach { groupAllusions[it.id] = it }
            if (hit.end > groupEnd) groupEnd = hit.end
        }
        flush()
        return matches
    }

    /** 按 id 直取条目；未入账返 null。 */
    fun byId(id: String): Allusion? = index.byId(id)

    companion object {
        /** 装配：索引只读，可重复查询。 */
        fun build(index: AllusionIndex): AllusionLookup = AllusionLookup(index)

        /** 文本口径便捷构造：解析两张表后建门面；缺表走索引层降级兜底。 */
        fun parse(
            forwardText: String?,
            reverseText: String?,
            log: DegradationLog? = null,
        ): AllusionLookup = build(AllusionIndex.build(forwardText, reverseText, log))
    }
}
