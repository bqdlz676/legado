package io.legado.app.core.text.layout.cache

/**
 * 条目数上限的泛型 LRU 缓存。
 *
 * 口径：按条目个数（不是字节 / 行数）淘汰；命中即把条目提到最前（MRU 端），
 * 超容量时先摘最久未访问（LRU 端）。条目内行数计量交给 [BudgetGuard]，
 * 本件只管条目顺序与条目容量，不估算占用。
 *
 * 边界：容量 ≤ 0 时退化为直通档——`put` 不落库、`get` 恒 miss、`size` 恒 0，
 * 不抛异常。为什么允许零容量：接线层尚未注入预算档位时，缓存应旁路直通，
 * 而不是崩在构造期或首次写入期。
 *
 * @param capacity 条目数上限；0 或负数视为零容量退化档。
 */
class PageCache<V>(private val capacity: Int) {

    /** 访问序 LinkedHashMap：get / put 命中即重排到 MRU 端，链表首位即 LRU 端。 */
    private val entries = LinkedHashMap<PageKey, V>(16, 0.75f, true)

    /** 当前条目数。 */
    val size: Int get() = entries.size

    /** 命中返回条目并把该条提到最前；未命中返回 null。 */
    fun get(key: PageKey): V? = entries[key]

    /**
     * 写入条目；超容量时从 LRU 端逐条逐出最旧条目，直到条目数回到上限内。
     * 重复键覆盖时先摘旧值再重新入账（视同重新访问，排到 MRU 端）。
     *
     * @return 因容量上限被逐出的条目值；本次未逐出返回 null。
     */
    fun put(key: PageKey, value: V): V? {
        if (capacity <= 0) return null
        entries.remove(key)
        entries[key] = value
        var evicted: V? = null
        while (entries.size > capacity) {
            val eldestKey = entries.keys.first()
            evicted = entries.remove(eldestKey)
        }
        return evicted
    }

    /**
     * 只清旧指纹条目：与现行指纹不一致的条目整批摘除，同指纹条目原样保留。
     *
     * 为什么不整表清空：失效粒度对齐版式指纹——同指纹下不同章的条目互不影响；
     * 局部刷新重算的场景里，保留现行指纹条目可避免二次重排。上层换字号 / 分栏后
     * 以新指纹调本方法，旧指纹条目随之整批失效。
     *
     * @param currentFingerprint 现行版式指纹串（[LayoutFingerprint.toFingerprint]）。
     * @return 被摘除的键清单，供统计与调试回执。
     */
    fun invalidateFingerprint(currentFingerprint: String): List<PageKey> {
        val stale = entries.keys.filter { it.layoutFingerprint != currentFingerprint }
        stale.forEach { entries.remove(it) }
        return stale
    }

    /** 引用是否已在缓存（只比对章序号 + 页序号，不比对指纹）。 */
    fun containsRef(ref: PageRef): Boolean = entries.keys.any { it.ref == ref }

    /** 全部已缓存引用，供预取窗口做跳过集合。 */
    fun cachedRefs(): Set<PageRef> = entries.keys.map { it.ref }.toSet()

    /** 清空全部条目；整书退出 / 全局复位时用。 */
    fun clear() {
        entries.clear()
    }
}
