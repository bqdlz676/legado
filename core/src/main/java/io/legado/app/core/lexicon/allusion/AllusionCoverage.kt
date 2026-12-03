package io.legado.app.core.lexicon.allusion

/**
 * 命中覆盖对账：给定一串命中，分出「已识别 / 未识别典面」；未识别返原串，
 * 供上层累计未解（对应 `_unresolved.tsv` 一类的长尾回收），本层不猜义、不补典。
 */
object AllusionCoverage {

    /**
     * 对账报告：已识别 / 未识别命中分列；[unresolvedSurfaces] 为未识别原串首现去重清单，
     * 原样保留调用方给的典面文本，不做归一。
     */
    data class Report(
        val identified: List<LemmaHit>,
        val unidentified: List<LemmaHit>,
        val unresolvedSurfaces: List<String>,
    ) {
        /** 未识别命中条数，供体检页计数。 */
        val unresolvedCount: Int get() = unidentified.size
    }

    /** 对账入口：典面在索引中能查到条目即已识别；查不到原样进未识别清单。 */
    fun evaluate(hits: List<LemmaHit>, index: AllusionIndex): Report {
        val identified = mutableListOf<LemmaHit>()
        val unidentified = mutableListOf<LemmaHit>()
        val unresolved = LinkedHashSet<String>()

        hits.forEach { hit ->
            if (index.allusionsOf(hit.surface).isNotEmpty()) {
                identified.add(hit)
            } else {
                unidentified.add(hit)
                unresolved.add(hit.surface)
            }
        }

        return Report(
            identified = identified.toList(),
            unidentified = unidentified.toList(),
            unresolvedSurfaces = unresolved.toList(),
        )
    }
}
