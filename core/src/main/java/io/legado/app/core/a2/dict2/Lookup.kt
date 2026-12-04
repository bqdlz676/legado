package io.legado.app.core.a2.dict2

/**
 * 词条查询索引：按词头分组，提供精确 / 前缀 / 模糊三路查询与多源命中择优。
 *
 * 为什么查询在内存分组上做而不是每次扫全表：词头集合相对稳定，分组一次后三路查询
 * 都落在小列表上；本层不做持久化，追加词条由重建索引承接。
 */
class DictIndex(entries: List<DictEntry>) {

    private val byHead: Map<String, List<DictEntry>> =
        entries.groupBy { it.headword }

    /** 精确匹配：词头完全相等，保持表内顺序。 */
    fun exact(word: String): List<DictEntry> = byHead[word].orEmpty()

    /** 精确匹配（忽略大小写）：归一后比较，兼容录入时大小写不一致。 */
    fun exactIgnoreCase(word: String): List<DictEntry> {
        val target = DictNormalizer.headword(word)
        return byHead.values.flatten().filter {
            DictNormalizer.headword(it.headword) == target
        }
    }

    /** 前缀匹配：词头以给定前缀开头；多源命中顺序与表内一致。 */
    fun prefix(prefix: String): List<DictEntry> =
        byHead.values.flatten().filter { it.headword.startsWith(prefix) }

    /**
     * 模糊匹配：词头包含查询串即命中；按命中强度打分降序，同票按来源优先级、
     * 释义更短者优先；[limit] 截断返回条数，非正视为不截断。
     */
    fun fuzzy(query: String, limit: Int = DEFAULT_LIMIT): List<DictEntry> {
        if (query.isEmpty()) return emptyList()
        val scored = byHead.values.flatten().filter { it.headword.contains(query) }
            .sortedWith(
                compareByDescending<DictEntry> { score(it.headword, query) }
                    .thenBy { sourceRank(it.source) }
                    .thenBy { it.definition.length },
            )
        return if (limit > 0) scored.take(limit) else scored
    }

    /** 按来源代号过滤；返回该来源下全部词条，保持表内顺序。 */
    fun bySource(source: String): List<DictEntry> =
        byHead.values.flatten().filter { it.source == source }

    /**
     * 多源合并：每个词头择优出一条代表词条，返回词头到代表词条的映射。
     * 代表词条的选取规则与 [pickBest] 一致；未命中词头不出现在映射中。
     */
    fun mergeByHead(): Map<String, DictEntry> =
        byHead.mapValues { (_, candidates) -> pickBest(candidates)!! }

    /**
     * 多源命中择优：来源优先级高者胜；同来源再看读音是否齐备，最后取释义更短者。
     * 候选为空返回 null，不造空回执。
     */
    fun pickBest(candidates: List<DictEntry>): DictEntry? =
        candidates.maxWithOrNull(
            compareBy({ sourceRank(it.source) }, { it.pronunciation.isNotEmpty() }, { -it.definition.length }),
        )

    /** 命中强度：精确 3、前缀 2、包含 1；越靠前越强。 */
    private fun score(headword: String, query: String): Int = when {
        headword == query -> 3
        headword.startsWith(query) -> 2
        else -> 1
    }

    /** 来源优先级：核心词典 > 通用词典 > 其余；数值越大越优先。 */
    private fun sourceRank(source: String): Int = when (source) {
        "core" -> 2
        "common" -> 1
        else -> 0
    }

    private companion object {
        /** 模糊查询默认返回条数上限。 */
        const val DEFAULT_LIMIT = 5
    }
}
