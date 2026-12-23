package io.legado.app.core.geo.place.gazetteer

/**
 * 词条归并与消歧解析器：建规范名 / 别名两张索引，同名异地按消歧键分桶。
 *
 * 为什么解析器持快照而非全局单例：词条与别名表由接线层多源汇总后以只读列表传入，
 * 本包不缓存库表；同一份快照两次解析结论逐位一致，便于单测反例回源。
 *
 * @param entries 规范词条快照；重复 id 只认首次（associateBy 稳定语义）。
 * @param aliases 别名归并关系；别名形态在入库索引进先规范化。
 */
class GazResolver(
    entries: List<GazEntry>,
    aliases: List<GazAlias> = emptyList(),
) {
    /** 主条目索引：id → 归并后的词条。 */
    private val idToEntry: Map<String, GazEntry>

    /** 规范名分桶：同一规范名下的异地词条全部收进同一列表。 */
    private val byCanonical: Map<String, List<GazEntry>>

    /** 别名索引：规范形态别名 → 主条目 id。 */
    private val aliasToId: Map<String, String>

    init {
        // 归并阶段：把别名表中指向本词条的别名补进主条目别名表；去重保序，
        // 为什么先补表再建索引——后续直查 / 别名命中都能读到完整别名清单。
        val merged = entries.map { entry ->
            val linkedAliases = aliases
                .filter { it.canonicalId == entry.id }
                .map { GazNormalizer.normalize(it.alias) }
            val aliasesMerged = (entry.aliases + linkedAliases).distinct()
            entry.copy(aliases = aliasesMerged)
        }
        idToEntry = merged.associateBy { it.id }
        byCanonical = merged.groupBy { it.canonical }
        aliasToId = aliases.associate { GazNormalizer.normalize(it.alias) to it.canonicalId }
    }

    /**
     * 查询主入口：原文 → 规范化 → 空名闸 → 别名归并 → 直查分桶 → 三态归类。
     *
     * 分支顺序：先查规范名直查桶；直查为空再走别名表；别名指向的主条目已被外部删除
     * （id 不在索引）时按查无处理，不抛异常。
     */
    fun lookup(raw: String?): GazLookupResult {
        val normalized = GazNormalizer.normalize(raw)
        if (GazNormalizer.isBlank(normalized)) {
            return GazLookupResult.EmptyName(
                raw = raw ?: "",
                reason = "原文规范化后为空，未进入地名词条查表。",
            )
        }

        val direct = byCanonical[normalized].orEmpty()
        val aliasId = aliasToId[normalized]
        val aliasEntry = if (aliasId != null) idToEntry[aliasId] else null
        val candidates = when {
            direct.isNotEmpty() -> direct
            aliasEntry != null -> listOf(aliasEntry)
            else -> emptyList()
        }

        return when {
            candidates.isEmpty() -> GazLookupResult.NotFound(
                raw = raw ?: normalized,
                reason = "规范名与别名表均未命中：$normalized",
            )

            candidates.size == 1 -> GazLookupResult.Hit(
                GazHit(
                    entry = candidates.first(),
                    // 直查非空时不算别名命中；直查落空才认定为别名归并途径。
                    viaAlias = direct.isEmpty() && aliasEntry != null,
                ),
            )

            // 同名异地：按 region → id 稳定排序，保证歧义清单顺序可复现。
            else -> GazLookupResult.Ambiguous(
                candidates = candidates.sortedWith(compareBy({ it.region }, { it.id })),
                reason = "规范名下存在 ${candidates.size} 条异地词条，需按地区注记二次消歧。",
            )
        }
    }
}
