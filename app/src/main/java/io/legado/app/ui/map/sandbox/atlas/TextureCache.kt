package io.legado.app.ui.map.sandbox.atlas

/** 纹理类别：图集 / 高度图 / 标签 / 标记钉 / 其他。 */
enum class TextureKind { ATLAS, HEIGHT, LABEL, PIN, OTHER }

/** 淘汰口径：全局 LRU 跨类别最久未用先出；按类别 LRU 先在最重的类别内淘汰。 */
enum class EvictionScope { GLOBAL_LRU, PER_KIND_LRU }

/**
 * 多类别 LRU 字节预算缓存（纯 JVM）。
 *
 * 规格 MAP-ATLAS-01：纹理按 kind 分套缓存；超预算按最久未用淘汰，命中提升新鲜度。
 * 计费以字节为准：同 key 覆盖时先扣旧条目字节再加新条目，sizeBytes 与实际一致。
 *
 * 线程安全：所有读写走同一把锁；命中只刷新时间戳，不改动条目集合之外的状态。
 *
 * @param maxBytes 总字节预算；0 或负数表示不保留任何条目（安全空缓存）。
 */
class TextureCache<T>(
    private val maxBytes: Long,
    private val evictionScope: EvictionScope = EvictionScope.GLOBAL_LRU,
) {
    private val lock = Any()

    private class Entry(
        val value: T,
        val size: Long,
        var tick: Long,
        var pinned: Boolean,
    )

    private val store = LinkedHashMap<Pair<TextureKind, String>, Entry>()
    private var tickCounter = 0L

    /** 当前占用字节数。 */
    var sizeBytes: Long = 0L
        private set

    /** 当前条目数。 */
    val entryCount: Int
        get() = synchronized(lock) { store.size }

    /**
     * 写入或覆盖条目；sizeBytes 小于 0 按 0 计。预算 0 或负数时不保留。
     * 覆盖同 key 先扣旧账再加新账，保证计费不重复不遗漏。
     */
    fun put(kind: TextureKind, key: String, value: T, sizeBytes: Long) {
        if (maxBytes <= 0) return
        val size = sizeBytes.coerceAtLeast(0L)
        synchronized(lock) {
            val k = kind to key
            store.remove(k)?.let { old -> this.sizeBytes -= old.size }
            tickCounter++
            store[k] = Entry(value, size, tickCounter, pinned = false)
            this.sizeBytes += size
            evictIfNeeded()
        }
    }

    /** 读命中：提升新鲜度（刷新时间戳）；未命中返回 null。 */
    fun get(kind: TextureKind, key: String): T? = synchronized(lock) {
        val entry = store[kind to key] ?: return null
        tickCounter++
        entry.tick = tickCounter
        entry.value
    }

    /** 钉住条目：淘汰时跳过；引用计数由调用方维护，这里只记布尔态。 */
    fun pin(kind: TextureKind, key: String) {
        synchronized(lock) { store[kind to key]?.pinned = true }
    }

    /** 解除钉住。 */
    fun unpin(kind: TextureKind, key: String) {
        synchronized(lock) { store[kind to key]?.pinned = false }
    }

    /** 移除单条；不存在则无动作。 */
    fun invalidate(kind: TextureKind, key: String) {
        synchronized(lock) {
            store.remove(kind to key)?.let { sizeBytes -= it.size }
        }
    }

    /** 清空全部条目并归零计费。 */
    fun clear() {
        synchronized(lock) {
            store.clear()
            sizeBytes = 0L
        }
    }

    /** 单类别当前占用字节。 */
    fun sizeForKind(kind: TextureKind): Long = synchronized(lock) {
        store.entries.filter { it.key.first == kind }.sumOf { it.value.size }
    }

    /** 超预算淘汰：按口径挑最久未用的未钉住条目，直到回到预算内。 */
    private fun evictIfNeeded() {
        while (sizeBytes > maxBytes) {
            val victim = pickVictim() ?: break
            store.remove(victim)?.let { sizeBytes -= it.size }
        }
    }

    private fun pickVictim(): Pair<TextureKind, String>? {
        val candidates = store.entries.filter { !it.value.pinned }
        if (candidates.isEmpty()) return null
        val pool = when (evictionScope) {
            EvictionScope.GLOBAL_LRU -> candidates
            EvictionScope.PER_KIND_LRU -> {
                // 按类别 LRU：先找占用最重的类别，只在该类别内挑最久未用。
                val heaviestKind = candidates
                    .groupBy { it.key.first }
                    .maxByOrNull { it.value.sumOf { e -> e.value.size } }?.key
                candidates.filter { it.key.first == heaviestKind }.ifEmpty { candidates }
            }
        }
        return pool.minByOrNull { it.value.tick }?.key
    }
}
