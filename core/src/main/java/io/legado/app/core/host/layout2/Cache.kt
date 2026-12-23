package io.legado.app.core.host.layout2

/**
 * 通用 LRU 缓存：访问序队首最久未用，超容量先踢队首；淘汰键按发生顺序留痕可回放。
 *
 * 口径与兜底：
 * - 容量 ≤0 判 invalid：整机退化为不缓存，get 恒 null、put 不落库，调用照常计数留痕。
 * - 淘汰序列 [evictionSequence] 按发生先后排列，供上层复盘热点流失，不做剪枝。
 * - 泛型键值只做相等比较，不要求可序列化；跨包不复用本件，避免键类型耦合。
 */
class Cache2<K, V>(private val capacity: Int) {

    /** 容量是否失效：≤0 不持缓存。 */
    val invalid: Boolean = capacity <= 0

    private val store = LinkedHashMap<K, V>(16, 0.75f, true)
    private val evictionLog = mutableListOf<K>()

    /** 读取：命中返值并提到队尾；未命中或 invalid 返 null。 */
    fun get(key: K): V? = if (invalid) null else store[key]

    /**
     * 写入：超容量淘汰最久未用键。
     *
     * @return 本次被淘汰的键；无淘汰或 invalid 返 null
     */
    fun put(key: K, value: V): K? {
        if (invalid) return null
        store[key] = value
        var evicted: K? = null
        while (store.size > capacity) {
            val eldest = store.keys.iterator().next()
            store.remove(eldest)
            evictionLog.add(eldest)
            evicted = eldest
        }
        return evicted
    }

    /** 淘汰序列回放：按发生先后复制一份，外部改动不影响内部日志。 */
    fun evictionSequence(): List<K> = evictionLog.toList()

    /** 当前持有的条目数。 */
    fun size(): Int = store.size
}
