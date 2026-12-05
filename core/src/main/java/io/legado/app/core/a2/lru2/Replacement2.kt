package io.legado.app.core.a2.lru2

/**
 * 置换策略内核：LRU / 2Q 计数、命中率统计、容量变化重排、淘汰顺序可复现。
 *
 * 结构：访问序存储 + 单调递增访问序号；命中提序并累计命中，未命中入队。LRU 单队，2Q 分热队 Am
 * 与新入队 A1：再次访问从 A1 提升到 Am，挤出优先淘汰 A1 队首，A1 空再淘汰 Am 队首。
 *
 * 纯算约束：可变状态全部封装在实例内，不持线程、不做 IO、无可变全局；同序列访问的队列与快照可复现。
 * 容量 ≤0 钳为 1 并标 CLAMPED；空 / 纯空白键留痕标 INVALID，不入队列、不计命中 / 未命中。
 */
class Replacement2(
    capacity: Int,
    val policy: Policy2 = Policy2.LRU,
) {

    /** 容量是否经越界钳制：≤0 不构成合法容量。 */
    private val capacityClamped: Boolean = capacity <= 0
    private val effectiveCapacity: Int = if (capacityClamped) 1 else capacity

    /** 访问序存储：remove 后回插队尾即提序；队首即最久未访问。 */
    private val store = LinkedHashMap<String, EntryRecord2>()

    private var seq = 0L
    private var hitCount = 0L
    private var missCount = 0L
    private var evictCount = 0L
    private var resizeCount = 0
    private var invalidKeys = 0
    private var lastEvicted: String? = null

    /** 当前条目数。 */
    fun size(): Int = store.size

    /** 只读记录视图（按当前访问序），供测试与上层复核队列归属与命中计数。 */
    fun records(): List<EntryRecord2> = store.values.toList()

    /**
     * 访问键：命中提序计命中，未命中入队计未命中。
     * @return PLAIN 正常访问；INVALID 为空白键留痕。
     */
    fun access(key: String): Mark2 {
        if (key.isBlank()) {
            invalidKeys++
            return Mark2.INVALID
        }
        seq++
        lastEvicted = null
        val existing = store.remove(key)
        if (existing != null) {
            hitCount++
            val queue = if (policy == Policy2.TWO_Q && existing.queue == Queue2.A1) Queue2.AM else existing.queue
            store[key] = existing.copy(hits = existing.hits + 1, lastSeq = seq, queue = queue)
        } else {
            missCount++
            val queue = if (policy == Policy2.TWO_Q) Queue2.A1 else Queue2.AM
            store[key] = EntryRecord2(key, hits = 1, lastSeq = seq, queue = queue)
        }
        lastEvicted = evictIfNeeded()
        return Mark2.PLAIN
    }

    /** 入账键；若触发容量挤出，返回被淘汰键；空白键返 null 并留 INVALID 痕。 */
    fun put(key: String): String? {
        if (key.isBlank()) {
            invalidKeys++
            return null
        }
        access(key)
        return lastEvicted
    }

    /** 可复现淘汰顺序：最久未访问居首；同序号按命中少、键名升序兜底。 */
    fun evictOrder(): List<String> = EvictOrder2.order(store.values.toList())

    /**
     * 容量变化重排：按淘汰序超出新容量的条目挤出，返回淘汰 / 保留回执。
     * 新容量 ≤0 由 [EvictOrder2.reorder] 钳为 1 并标 CLAMPED。
     */
    fun resize(newCapacity: Int): EvictOutcome2 {
        val outcome = EvictOrder2.reorder(store.values.toList(), newCapacity, policy)
        outcome.evicted.forEach { store.remove(it) }
        resizeCount++
        return outcome
    }

    /** 取只读快照：冻结命中 / 未命中 / 淘汰 / 重排计数与三态分桶。 */
    fun snapshot(): LruStats2 = LruStats2(
        rounds = (hitCount + missCount).toInt(),
        accessCount = (hitCount + missCount).toInt(),
        hitCount = hitCount.toInt(),
        missCount = missCount.toInt(),
        evictCount = evictCount.toInt(),
        resizeCount = resizeCount,
        assumedCount = if (store.isEmpty()) 1 else 0,
        clampedCount = if (capacityClamped) 1 else 0,
        invalidCount = invalidKeys,
    )

    /** 容量挤出：LRU 汰队首；2Q 先汰 A1 队首，A1 空汰 Am 队首。 */
    private fun evictIfNeeded(): String? {
        if (store.size <= effectiveCapacity) return null
        val victim = when (policy) {
            Policy2.LRU -> store.entries.first().key
            Policy2.TWO_Q -> store.entries.firstOrNull { it.value.queue == Queue2.A1 }?.key
                ?: store.entries.first().key
        }
        store.remove(victim)
        evictCount++
        return victim
    }
}
