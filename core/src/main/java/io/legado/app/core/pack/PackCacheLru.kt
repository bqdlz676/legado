package io.legado.app.core.pack

import io.legado.app.core.port.ClockPort

/**
 * 内容包 LRU 缓存：按最近访问序淘汰最久未用项，条目数 / 字节数双预算；
 * 内置包受保护，永不被淘汰。
 *
 * 为什么单独成件：缓存留哪几包、先丢哪几包是规则判定，不碰磁盘与全局实例；
 * 时钟经 [ClockPort] 注入，测试可钉住访问序，不依赖系统时钟。
 */
class PackCacheLru(
    private val clock: ClockPort,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val maxBytes: Long = DEFAULT_MAX_BYTES,
) {
    private val access = LinkedHashMap<String, Long>()
    private val sizes = HashMap<String, Long>()
    private val protectedIds = mutableSetOf<String>()

    /** 登记一包；重复登记刷新字节数与访问时刻。 */
    fun register(packId: String, sizeBytes: Long, isProtected: Boolean = false) {
        access.remove(packId)
        access[packId] = clock.nowMillis()
        sizes[packId] = sizeBytes.coerceAtLeast(0L)
        if (isProtected) protectedIds.add(packId)
    }

    /** 命中缓存：刷新访问时刻。 */
    fun touch(packId: String) {
        if (packId in access) {
            access.remove(packId)
            access[packId] = clock.nowMillis()
        }
    }

    /** 摘除一包（卸载 / 回滚落点切换时调用）。 */
    fun remove(packId: String) {
        access.remove(packId)
        sizes.remove(packId)
        protectedIds.remove(packId)
    }

    /** 缓存条目数（含受保护内置包）。 */
    fun size(): Int = access.size

    /** 包是否在缓存内。 */
    fun contains(packId: String): Boolean = packId in access

    /**
     * 触发淘汰：按访问时刻升序，最久未用先出；回到预算内停止。
     * @return 被淘汰的包标识，按淘汰先后排列。
     */
    fun evict(): List<String> {
        val evicted = ArrayList<String>()
        val ordered = access.entries.sortedBy { it.value }
        for ((packId, _) in ordered) {
            if (packId in protectedIds) continue
            val overEntries = access.size > maxEntries
            val overBytes = sizes.values.sum() > maxBytes
            if (!overEntries && !overBytes) break
            remove(packId)
            evicted.add(packId)
        }
        return evicted
    }

    companion object {
        /** 缓存条目默认上限：超出即按 LRU 淘汰最久未用。 */
        const val DEFAULT_MAX_ENTRIES: Int = 16

        /** 缓存字节默认上限 256 MiB：超水位先淘汰最久未用。 */
        const val DEFAULT_MAX_BYTES: Long = 256L * 1024L * 1024L
    }
}
