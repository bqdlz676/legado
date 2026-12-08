package io.legado.app.core.reading.pagecache.cache

import io.legado.app.core.reading.pagecache.key.PageKey

/**
 * 缓存条目：页键 [key] + 字节估算 [byteSize] + 最后访问时刻 [lastAccessMs]；不可变。
 *
 * 〔口径〕
 * - 字节估算负值夹到 0；非法页键不出条目（[of] 返 null），由调用方判失档。
 * - 时刻由调用方以 `nowMs` 入参注入，本层不读系统钟；刷新访问时刻走 [touch] 返新条目，
 *   不在原条目上改字段（不可变）。
 */
data class PageEntry(
    val key: PageKey,
    val byteSize: Int,
    val lastAccessMs: Int,
) {

    /** 返一条访问时刻刷新为 [nowMs] 的副本；其余字段不变。 */
    fun touch(nowMs: Long): PageEntry = copy(lastAccessMs = nowMs.toInt())

    companion object {
        /** 组装；键非法返 null，字节估算负夹到 0，不抛异常。 */
        fun of(key: PageKey, byteSize: Long, lastAccessMs: Long): PageEntry? =
            if (!key.valid) null else
                PageEntry(key, byteSize.coerceAtLeast(0).toInt(), lastAccessMs.toInt())
    }
}
