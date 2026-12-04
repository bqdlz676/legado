package io.legado.app.core.a2.lexindex

/** 检索支路：同一词形可被一条或多条支路同时命中。 */
enum class LookupRoute {

    /** 词头全等。 */
    EXACT,

    /** 词头以查询串为前缀。 */
    PREFIX,

    /** 拼音首字母串全等。 */
    PINYIN_INITIAL,
}

/**
 * 单条命中结果。
 *
 * @param entry 命中词条
 * @param route 首要命中支路（多支路命中时按优先级 EXACT > PREFIX > PINYIN_INITIAL 取）
 * @param merged 是否被两条及以上支路同时命中；同词头去重后只留一条
 */
data class LookupHit(
    val entry: LexEntry,
    val route: LookupRoute,
    val merged: Boolean,
)

/** 检索结论：有命中与全空互斥；全空显式标 noHit，不出空壳列表。 */
sealed interface LookupResult {

    /** 支路命中序列；已按权重降序、词头升序排好。 */
    data class Hits(val hits: List<LookupHit>) : LookupResult

    /** 三路皆空：查询串空白或索引内无匹配。 */
    data object NoHit : LookupResult
}

/**
 * 词典检索索引：装载词条后按首字分桶，支持精确 / 前缀 / 拼音首字母三路检索，
 * 多路结果按权重降序合并去重。纯 JVM，不读外部词典资源、不联网。
 *
 * 装载口径：空白词头判 invalid 跳过；同词头重复登记以后装覆盖先装，避免同一词形在结果里成双。
 */
class LexIndex(entries: List<LexEntry>) {

    private val byHeadword: Map<String, LexEntry>

    // 检索期累加器：只增不改，统计快照在读取时刻复制当前值，避免快照后被后续查询污染。
    private var exactHits = 0
    private var prefixHits = 0
    private var initialHits = 0
    private var mergedCount = 0
    private var noHitCount = 0

    /** 已装载有效词条数；空白词头不计入。 */
    val entryCount: Int get() = byHeadword.size

    init {
        val kept = entries.filterNot { it.headword.isBlank() }
        byHeadword = kept.associateBy { it.headword }
    }

    /** 精确查：词头全等才命中。 */
    fun exact(query: String): LookupResult {
        if (query.isBlank()) return markNoHit()
        val entry = byHeadword[query] ?: return markNoHit()
        exactHits += 1
        return LookupResult.Hits(listOf(LookupHit(entry, LookupRoute.EXACT, merged = false)))
    }

    /** 前缀查：词头以查询串开头；查询串超长时钳到最长词头长度再比。 */
    fun prefix(query: String): LookupResult {
        val q = clampPrefix(query, maxHeadwordLength())
        if (q.isEmpty()) return markNoHit()
        val matched = byHeadword.values.filter { it.headword.startsWith(q) }
        if (matched.isEmpty()) return markNoHit()
        prefixHits += matched.size
        return LookupResult.Hits(matched.map { LookupHit(it, LookupRoute.PREFIX, merged = false) })
    }

    /** 拼音首字母查：音节首字母串全等；无拼音词条不走此路。 */
    fun pinyinInitial(initials: String): LookupResult {
        if (initials.isBlank()) return markNoHit()
        val key = initials.trim().lowercase()
        val matched = byHeadword.values.filter { it.pinyinInitials == key }
        if (matched.isEmpty()) return markNoHit()
        initialHits += matched.size
        return LookupResult.Hits(matched.map {
            LookupHit(it, LookupRoute.PINYIN_INITIAL, merged = false)
        })
    }

    /**
     * 三路合并检索：汉字查询走精确 + 前缀，拼音首字母（可选）走第三路；
     * 同词头跨路命中只留一条并标 merged，结果按权重降序、词头升序排。
     */
    fun search(query: String, initials: String? = null): LookupResult {
        val exactMatches = collectExact(query)
        val prefixMatches = collectPrefix(query)
        val initialMatches = if (initials.isNullOrBlank()) emptyList() else collectInitial(initials)

        if (exactMatches.isEmpty() && prefixMatches.isEmpty() && initialMatches.isEmpty()) {
            return markNoHit()
        }

        exactHits += exactMatches.size
        prefixHits += prefixMatches.size
        initialHits += initialMatches.size

        val byRoute = linkedMapOf(
            LookupRoute.EXACT to exactMatches,
            LookupRoute.PREFIX to prefixMatches,
            LookupRoute.PINYIN_INITIAL to initialMatches,
        )
        val grouped = LinkedHashMap<String, MutableMap<LookupRoute, LexEntry>>()
        byRoute.forEach { (route, matched) ->
            matched.forEach { entry ->
                grouped.getOrPut(entry.headword) { linkedMapOf() }[route] = entry
            }
        }

        val hits = grouped.map { (_, routes) ->
            val entry = routes.values.first()
            val merged = routes.size > 1
            if (merged) mergedCount += 1
            LookupHit(entry, primaryRoute(routes.keys), merged)
        }.sortedWith(compareByDescending<LookupHit> { it.entry.weight }
            .thenBy { it.entry.headword })

        return LookupResult.Hits(hits)
    }

    /** 装载态只读统计快照；空索引交归零口径。 */
    fun stats(): LexStats = LexStats.snapshot(
        entryCount = entryCount,
        bucketCount = LexBucket.BUCKET_COUNT,
        exactHits = exactHits,
        prefixHits = prefixHits,
        initialHits = initialHits,
        noPinyin = byHeadword.values.count { !it.hasPinyin },
        noAnchor = byHeadword.values.count { !it.hasAnchor },
        merged = mergedCount,
        noHit = noHitCount,
    )

    private fun collectExact(query: String): List<LexEntry> =
        byHeadword[query]?.let { listOf(it) } ?: emptyList()

    private fun collectPrefix(query: String): List<LexEntry> {
        val q = clampPrefix(query, maxHeadwordLength())
        if (q.isEmpty()) return emptyList()
        return byHeadword.values.filter { it.headword.startsWith(q) }
    }

    private fun collectInitial(initials: String): List<LexEntry> {
        val key = initials.trim().lowercase()
        return byHeadword.values.filter { it.pinyinInitials == key }
    }

    /** 前缀钳长：超长前缀不可能是任何词头的前缀，钳到最长词头长度后走统一比较，避免空扫全表。 */
    internal fun clampPrefix(query: String, maxLen: Int): String = when {
        maxLen <= 0 -> ""
        query.length > maxLen -> query.substring(0, maxLen)
        else -> query
    }

    private fun maxHeadwordLength(): Int =
        byHeadword.keys.maxByOrNull { it.length }?.length ?: 0

    /** 首要支路：精确优先，其次前缀，最后拼音首字母；优先级高的支路代表这条命中。 */
    private fun primaryRoute(routes: Set<LookupRoute>): LookupRoute = when {
        LookupRoute.EXACT in routes -> LookupRoute.EXACT
        LookupRoute.PREFIX in routes -> LookupRoute.PREFIX
        else -> LookupRoute.PINYIN_INITIAL
    }

    private fun markNoHit(): LookupResult {
        noHitCount += 1
        return LookupResult.NoHit
    }
}
