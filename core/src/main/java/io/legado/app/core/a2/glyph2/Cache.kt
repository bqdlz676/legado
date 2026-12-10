package io.legado.app.core.a2.glyph2

/**
 * 字形缓存键：字体 + 码点 + 字号。
 * 三者任一不同即不同字形：同码点在不同字号下位图不同，同字号在不同字体下轮廓不同。
 */
data class GlyphKey(val font: String, val codePoint: Int, val sizePx: Int) {

    /** 键是否非法：码点越界或落在 UTF-16 代理区；非法键不进缓存。 */
    val invalid: Boolean get() = !isValidCodePoint(codePoint)
}

/** 淘汰记录：被逐出的条目与原因，供上层回写冷缓存或对账；本层不回源删原始字形。 */
data class GlyphEviction<K, V>(val key: K, val value: V?, val reason: String)

/**
 * 字形缓存：访问序链表 + 容量上限，满员按 LRU 淘汰最久未访问项。
 *
 * 为什么用 LinkedHashMap 的访问序模式：手写双向链表要自己维护断链与首尾指针，
 * 头删、尾插、访问提序任一边界都容易出悬空节点；JDK 访问序链表已兜住这些不变量，
 * 本层只叠加容量闸与淘汰留痕。码点非法的键判 invalid，不存不读，计数进画像。
 */
class GlyphCache<V>(
    capacity: Int,
    private val recorder: GlyphStatsRecorder = GlyphStatsRecorder(),
) {

    /** 容量闸是否失效：≤0 不构成合法容量，不存任何条目。 */
    private val capacityInvalid: Boolean = capacity <= 0

    private val effectiveCapacity: Int = if (capacityInvalid) 0 else capacity

    /** 访问序存储：get 命中即把条目提到队尾，队首即最久未访问。 */
    private val store = LinkedHashMap<GlyphKey, V>(16, 0.75f, true)

    /** 当前条目数；invalid 缓存恒 0。 */
    fun size(): Int = store.size

    /**
     * 写入条目；返回本次触发的淘汰记录（覆写同键或容量挤出）。
     * 非法键与失效容量下直接忽略写入，不抛异常——配置错误应由上层巡检，不能让缓存炸调用方。
     */
    fun put(key: GlyphKey, value: V): GlyphEviction<GlyphKey, V>? {
        if (key.invalid) {
            recorder.recordInvalid()
            return null
        }
        if (capacityInvalid) return null
        recorder.recordRequest()
        val previous = store.put(key, value)
        if (previous != null) {
            return GlyphEviction(key, previous, "overwrite")
        }
        while (store.size > effectiveCapacity) {
            val eldest = store.entries.first()
            store.remove(eldest.key)
            recorder.recordEviction()
            return GlyphEviction(eldest.key, eldest.value, "capacity")
        }
        return null
    }

    /** 读取条目；命中提序并计命中，未命中计未命中；非法键直接返 null，不重复计 invalid。 */
    fun get(key: GlyphKey): V? {
        if (key.invalid) {
            return null
        }
        if (capacityInvalid) {
            recorder.recordMiss()
            return null
        }
        recorder.recordRequest()
        val value = store[key]
        if (value != null) {
            recorder.recordHit()
        } else {
            recorder.recordMiss()
        }
        return value
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): GlyphStats = recorder.snapshot()

    /** 清空条目；计数不回零，保留本轮运行的访问画像供对账。 */
    fun clear() {
        store.clear()
    }
}
