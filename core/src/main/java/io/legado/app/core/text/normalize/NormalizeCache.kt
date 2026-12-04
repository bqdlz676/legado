package io.legado.app.core.text.normalize

/**
 * 归一结果 LRU 缓存：按原文串缓存 [NormalizedText]，命中 / 未命中分别计数。
 *
 * 为什么需要缓存：同一章节文本会被匹配层、检索层、注疏层反复归一；归一本身是纯函数，
 * 同输入同输出，缓存直接复用结果可省重复扫描。缓存只存不可变结果，不存可变中间态。
 *
 * 〔一致性口径〕同一输入两次归一结果必须一致：缓存条目是不可变 [NormalizedText]，
 * 命中时直返同一实例；归一器本身不持随机态，不随调用次序变值。
 *
 * 〔边界口径〕容量 ≤ 0 时不缓存、每次当场计算，不抛异常；超容量按最久未用序淘汰。
 */
class NormalizeCache(
    /** 缓存容量（条目数）；缺省 [DEFAULT_CAPACITY]。 */
    private val capacity: Int = DEFAULT_CAPACITY,
) {

    /** 访问序链表：头 = 最久未用，尾 = 最近使用；读写即刷新次序，淘汰从头取。 */
    private val store = LinkedHashMap<String, NormalizedText>(INITIAL_CAPACITY, LOAD_FACTOR, true)

    /** 命中计数：键已存在并直接复用的次数。 */
    private var hitCount: Int = 0

    /** 未命中计数：键空位、当场计算并回填的次数。 */
    private var missCount: Int = 0

    /**
     * 取归一结果：先查缓存，命中复用并计命中；未命中调 [compute] 当场算、回填并计未命中。
     *
     * @param text 原文串，作缓存键；空串也走同一口径。
     * @param compute 未命中时的当场计算闭包；缓存不内置归一器，解耦便于换档位 / 换表。
     * @return 归一结果；命中与未命中返回的结果口径一致。
     */
    fun get(text: String, compute: (String) -> NormalizedText): NormalizedText {
        store[text]?.let { cached ->
            hitCount += 1
            return cached
        }
        missCount += 1
        val computed = compute(text)
        if (capacity > 0) {
            evictIfNeeded()
            store[text] = computed
        }
        return computed
    }

    /** 当前命中率：无历史请求记 0；分母为命中 + 未命中总数。 */
    fun hitRate(): Float {
        val total = hitCount + missCount
        if (total == 0) return 0f
        return hitCount.toFloat() / total.toFloat()
    }

    /** 命中计数（次）；供外层留痕，不做百分比展示。 */
    fun hits(): Int = hitCount

    /** 未命中计数（次）；供外层留痕，不做百分比展示。 */
    fun misses(): Int = missCount

    /** 超容量按 LRU 序淘汰最久未用条目；容量 ≤ 0 时不进入本路径。 */
    private fun evictIfNeeded() {
        while (store.size >= capacity && store.isNotEmpty()) {
            val eldest = store.keys.iterator().next()
            store.remove(eldest)
        }
    }

    companion object {
        /** 缺省容量：256 条原文串；单章高频词量级下足够压住重复归一，不占常驻内存。 */
        const val DEFAULT_CAPACITY: Int = 256

        /** 链表初始容量：按容量预分配档位，避免频繁扩容；与淘汰策略无关。 */
        private const val INITIAL_CAPACITY: Int = 64

        /** 链表负载因子：JDK 默认 0.75，访问序链表沿用，不另造阈值。 */
        private const val LOAD_FACTOR: Float = 0.75f
    }
}
