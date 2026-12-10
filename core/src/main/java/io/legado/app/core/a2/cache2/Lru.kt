package io.legado.app.core.a2.cache2

/** 淘汰记录：被逐出的条目与原因，供上层回写冷存储或对账；本层不回源删原始数据。 */
data class Eviction<K, V>(val key: K, val value: V?, val reason: String)

/**
 * LRU 缓存：访问序链表 + 容量上限。
 * 容量 ≤0 判 invalid：不存任何条目、读返 null；请求计数照常累计，便于上层识别配置错误。
 *
 * 为什么用 LinkedHashMap 的访问序模式：手写双向链表要自己维护断链与首尾指针，
 * 头删、尾插、访问提序任一边界都容易出悬空节点；JDK 访问序链表已兜住这些不变量，
 * 本层只叠加容量闸与淘汰留痕。
 */
class LruCache<K, V>(capacity: Int) {

    /** 容量闸是否失效：≤0 不构成合法容量。 */
    val capacityInvalid: Boolean = capacity <= 0

    private val effectiveCapacity: Int = if (capacityInvalid) 0 else capacity

    /** 访问序存储：get 命中即把条目提到队尾，队首即最久未访问。 */
    private val store = LinkedHashMap<K, V>(16, 0.75f, true)

    private var hits = 0L
    private var misses = 0L
    private var evictions = 0L
    private var partialKeyHits = 0L

    /** 当前条目数；invalid 缓存恒 0。 */
    fun size(): Int = store.size

    /**
     * 写入条目；返回本次触发的淘汰记录（覆写同键或容量挤出）。
     * invalid 容量下直接忽略写入，不抛异常——配置错误应由上层巡检，不能让缓存炸调用方。
     */
    fun put(key: K, value: V, partialKey: Boolean = false): Eviction<K, V>? {
        if (capacityInvalid) return null
        val previous = store.put(key, value)
        if (previous != null) {
            return Eviction(key, previous, "overwrite")
        }
        while (store.size > effectiveCapacity) {
            val eldest = store.entries.first()
            store.remove(eldest.key)
            evictions++
            return Eviction(eldest.key, eldest.value, "capacity")
        }
        return null
    }

    /** 读取条目；命中提序并计命中，未命中计未命中。partialKey 标记缺键支路命中。 */
    fun get(key: K, partialKey: Boolean = false): V? {
        if (capacityInvalid) {
            misses++
            return null
        }
        val value = store[key]
        if (value != null) {
            hits++
            if (partialKey) partialKeyHits++
        } else {
            misses++
        }
        return value
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): CacheStats = CacheStats(hits, misses, evictions, partialKeyHits)

    /** 清空条目；计数不回零，保留本轮运行的访问画像供对账。 */
    fun clear() {
        store.clear()
    }
}
