package io.legado.app.core.library.cache

/**
 * 固定容量 LRU 缓存（纯 JVM，自实现淘汰，不依赖第三方缓存库）。
 *
 * 为什么 LRU 自己实现：本规格只需要「最久未用先淘汰 + 命中/未命中计数」这一段语义，
 * 引入 Guava / Caffeine 一类库会把 core 的纯 JVM 复用面绑上外部依赖，违背 core 零平台、
 * 零三方库的立件前提。内部只借助 JDK 标准库 [LinkedHashMap] 的 accessOrder 重排语义：
 * get / put 访问后条目自动移到队尾，队首即最久未用；淘汰动作、命中计数与容量判定
 * 全部在本件内完成，没有借用任何现成 LRU 实现类。
 *
 * 计数口径：[hits] / [misses] 用 Long 累计，防长跑溢出 Int；[remove] 不改变命中计数。
 *
 * @param capacity 容量上限，必须 ≥1；超出容量时淘汰队首（最久未用）条目
 * @param K 键类型；@param V 值类型
 */
class LruCache<K, V>(val capacity: Int) {

    init {
        require(capacity >= 1) { "缓存容量必须为正整数" }
    }

    // accessOrder = true：访问即重排，队首最久未用，队尾最近使用。
    private val map = LinkedHashMap<K, V>(capacity.coerceAtLeast(4), 0.75f, true)

    /** 累计命中次数（Long 防溢出）。 */
    var hits: Long = 0L
        private set

    /** 累计未命中次数（Long 防溢出）。 */
    var misses: Long = 0L
        private set

    /** 当前缓存条目数。 */
    val size: Int
        get() = map.size

    /** 取条目：命中记 [hits]，未命中记 [misses]；命中后该条目标记为最近使用。 */
    fun get(key: K): V? {
        val value = map[key]
        if (value == null) {
            misses++
        } else {
            hits++
        }
        return value
    }

    /** 写入条目；已有键则覆盖并标记最近使用；超出容量即淘汰队首最久未用项，直到回到容量内。 */
    fun put(key: K, value: V) {
        map[key] = value
        while (map.size > capacity) {
            val eldest = map.keys.iterator().next()
            map.remove(eldest)
        }
    }

    /** 移除条目，返回被移除的旧值；不存在返回 `null`。 */
    fun remove(key: K): V? = map.remove(key)
}
