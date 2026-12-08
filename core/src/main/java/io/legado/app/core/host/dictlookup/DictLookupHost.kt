package io.legado.app.core.host.dictlookup

/**
 * 词典查词与历史宿主（纯 JVM，无 IO / 协程 / 日志 / 随机 / 系统时钟）。
 *
 * 规则口径：
 * - 匹配：[LookupMode.Exact] 全等；[LookupMode.Prefix] 前缀；[LookupMode.Fuzzy] 包含。
 *   命中结果按 score 降序，同分按词面字典序升序；空词直接返回空表。
 * - 历史：记录按词面大小写不敏感归一并去重；重复词前置（移到最新位并刷新字段）；
 *   超容量淘汰最旧（历史表尾）。上屏顺序为新到旧。
 * - 建议：前缀大小写不敏感匹配历史词；limit 夹到 1..20；空前缀返回空表。
 */
class DictLookupHost(capacity: Int) {

    private val capacity: Int = capacity.coerceAtLeast(MIN_CAPACITY)

    /** 历史表，内部恒为新到旧（表头最新）。 */
    private val entries: MutableList<LookupEntry> = mutableListOf()

    /** 累计统计只读快照，不参与匹配判定。 */
    private var stats: DictLookupStats = DictLookupStats.Empty

    /**
     * 在词典池 [pool] 中按 [mode] 匹配 [word]。
     * 空词返回空表，不计入统计；结果按 score 降序、同分按词升序。
     * 为什么同分兜底词面：评分相同批次按字典序定序，重跑排位稳定。
     */
    fun lookup(word: String, pool: List<LookupHit>, mode: LookupMode): List<LookupHit> {
        if (word.trim().isEmpty()) return emptyList()
        val matched = pool.filter { hit -> matches(hit.word, word, mode) }
        val sorted = matched.sortedWith(
            compareByDescending<LookupHit> { it.score }.thenBy { it.word },
        )
        stats = if (sorted.isEmpty()) stats.bumpMiss() else stats.bumpHit()
        return sorted
    }

    /** 记录一条查词历史；同词（大小写不敏感）重复则前置并覆盖，超容淘汰最旧。为什么归一键归一：避免 Apple/apple 各占一条历史。 */
    fun record(entry: LookupEntry) {
        val key = normalizeKey(entry.word)
        if (key.isEmpty()) return
        entries.removeAll { normalizeKey(it.word) == key }
        entries.add(0, entry)
        while (entries.size > capacity) entries.removeAt(entries.size - 1)
    }

    /** 历史只读副本，新到旧；返回 toList 副本，外部改不动内部表头顺序。 */
    fun history(): List<LookupEntry> = entries.toList()

    /** 清空全部历史；累计统计保留，清历史不抹掉命中上报。 */
    fun clearHistory() {
        entries.clear()
    }

    /**
     * 按前缀从历史词中给建议；limit 夹到 [MIN_SUGGEST_LIMIT]..[MAX_SUGGEST_LIMIT]；
     * 空前缀返回空表；同词面（大小写不敏感）去重，保持历史新到旧顺序。
     */
    fun suggest(prefix: String, limit: Int): List<String> {
        val needle = prefix.trim().lowercase()
        if (needle.isEmpty()) return emptyList()
        val clipped = limit.coerceIn(MIN_SUGGEST_LIMIT, MAX_SUGGEST_LIMIT)
        val seen = mutableSetOf<String>()
        val out = mutableListOf<String>()
        for (entry in entries) {
            val word = entry.word.trim()
            val key = word.lowercase()
            if (!seen.add(key)) continue
            if (key.startsWith(needle)) out.add(word)
            if (out.size >= clipped) break
        }
        return out
    }

    /** 当前累计统计只读快照；字段全为 val，透出后内部计数不被外部改乱。 */
    fun stats(): DictLookupStats = stats

    private fun matches(word: String, query: String, mode: LookupMode): Boolean = when (mode) {
        LookupMode.Exact -> word == query
        LookupMode.Prefix -> word.startsWith(query)
        LookupMode.Fuzzy -> word.contains(query)
    }

    private fun normalizeKey(word: String): String = word.trim().lowercase()

    companion object {
        private const val MIN_CAPACITY = 1
        private const val MIN_SUGGEST_LIMIT = 1
        private const val MAX_SUGGEST_LIMIT = 20
    }
}
