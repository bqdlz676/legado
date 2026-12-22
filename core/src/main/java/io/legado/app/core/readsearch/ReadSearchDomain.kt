package io.legado.app.core.readsearch

/**
 * READ-SEARCH-01 书内分域搜索内核（正文 / 笔记 / 批注 / 书签）。
 *
 * 规格落点（§6.3 READ-SEARCH-01）：正文/笔记/批注/书签分域；笔记/批注可从列表跳回原文定位；
 * 搜索历史可清除。断言：四域各查有结果；点结果定位到原页；清历史后为空态卡。
 * kill switch：索引缺失回退全书子串搜。
 *
 * 基线差距：保留件正文搜索只分「章节名 / 正文」，笔记/批注/书签无独立搜索域；本件先把域模型、
 * 命中记录、历史清除与回退规则收口为纯内核，上层面板按域接数据源。
 *
 * 二阶影响：
 *  - 命中记录自带章节序号与锚点原文，定位跳转不依赖搜索面板内存态；
 *  - 历史按域可选，清除后历史列表走空态卡，不伪造热门词；
 *  - 索引缺失时只退化为正文子串搜，不跨域乱猜命中。
 */
enum class ReadSearchDomain {

    /** 正文（章节内容）。 */
    BODY,

    /** 笔记（用户笔记/摘记）。 */
    NOTE,

    /** 批注（划线旁注）。 */
    ANNOTATION,

    /** 书签。 */
    BOOKMARK;

    /** 域中文名（面板 Tab 文案）。 */
    val label: String
        get() = when (this) {
            BODY -> "正文"
            NOTE -> "笔记"
            ANNOTATION -> "批注"
            BOOKMARK -> "书签"
        }
}

/**
 * 一条书内命中记录。
 *
 * @param domain 命中所属域。
 * @param bookKey 书目稳定键。
 * @param chapterIndex 章节序号（定位跳转用；书签/批注可为负表示挂在书级）。
 * @param anchorText 锚点原文（高亮与回跳定位依据）。
 * @param contextSnippet 命中上下文片段（列表预览文案）。
 */
data class ReadSearchHit(
    val domain: ReadSearchDomain,
    val bookKey: String,
    val chapterIndex: Int,
    val anchorText: String,
    val contextSnippet: String,
)

/** 一条搜索历史。 */
data class ReadSearchHistoryEntry(
    val query: String,
    val domain: ReadSearchDomain?,
    val timestamp: Long,
)

/** 历史持久化契约；上层接 SP / 表，默认内存实现用于单测兜底。 */
interface ReadSearchHistoryStore {

    fun entries(): List<ReadSearchHistoryEntry>

    fun add(entry: ReadSearchHistoryEntry)

    /** 清除全部历史；清除后 [entries] 为空。 */
    fun clear()
}

/**
 * 分域搜索裁决内核：域过滤、历史管理、索引缺失回退规则。
 */
object ReadSearchKernel {

    /**
     * 按选中域过滤命中。
     * @param hits 全量命中。
     * @param domains 选中域；空集表示未选域，回退仅正文（避免跨域乱出结果）。
     */
    fun filterByDomain(hits: List<ReadSearchHit>, domains: Set<ReadSearchDomain>): List<ReadSearchHit> {
        if (domains.isEmpty()) return hits.filter { it.domain == ReadSearchDomain.BODY }
        return hits.filter { it.domain in domains }
    }

    /**
     * 索引是否可用：数据源声明各域索引条数；任一域索引缺失时回退规则见 [fallbackDomains]。
     */
    fun indexAvailable(perDomainCount: Map<ReadSearchDomain, Int>): Boolean =
        perDomainCount.values.all { it >= 0 }

    /**
     * 索引缺失时的回退域：只保留正文子串搜；其余域不出命中（kill switch 口径）。
     */
    fun fallbackDomains(unavailable: Set<ReadSearchDomain>): Set<ReadSearchDomain> =
        if (ReadSearchDomain.BODY in unavailable) emptySet() else setOf(ReadSearchDomain.BODY)

    /** 历史清除后是否为空态：历史为空时面板应出空态卡。 */
    fun historyEmpty(entries: List<ReadSearchHistoryEntry>): Boolean = entries.isEmpty()

    /** 历史去重：同词 + 同域只保留最新一条；新记录排前。 */
    fun dedupe(entries: List<ReadSearchHistoryEntry>): List<ReadSearchHistoryEntry> {
        val seen = LinkedHashSet<Pair<String, ReadSearchDomain?>>()
        val out = ArrayList<ReadSearchHistoryEntry>()
        for (entry in entries.sortedByDescending { it.timestamp }) {
            val key = entry.query.trim() to entry.domain
            if (key.first.isEmpty() || !seen.add(key)) continue
            out.add(entry)
        }
        return out
    }
}

/** 进程内默认历史实现：同步 list。 */
class MemoryReadSearchHistoryStore : ReadSearchHistoryStore {

    private val lock = Any()
    private val entries = ArrayList<ReadSearchHistoryEntry>()

    override fun entries(): List<ReadSearchHistoryEntry> = synchronized(lock) {
        entries.toList()
    }

    override fun add(entry: ReadSearchHistoryEntry) {
        synchronized(lock) { entries.add(entry) }
    }

    override fun clear() = synchronized(lock) { entries.clear() }
}
