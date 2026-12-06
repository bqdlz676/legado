package io.legado.app.core.host.thumb.cache

/**
 * 缩略图淘汰顺序：确定性排序，先冷后热，同热度按键字典序兜底。
 *
 * 为什么必须确定：淘汰结果要能复现——同一份索引，两次算出来的牺牲对象一致，
 * 单测与线上日志才能对得上。为什么加字典序兜底：仅按时刻排序时，同毫秒批量写入的
 * 条目先后随机，会变成隐性抖动；键串化字典序是全序，排到底就不再有并列。
 */
object ThumbEvict {

    /** 待淘汰候选记录（不可变）。 */
    data class Entry(
        val key: ThumbKey,
        val lastUsedMs: Long,
        val sizeBytes: Long,
    ) {
        init {
            require(lastUsedMs >= 0) { "lastUsedMs must be non-negative, got $lastUsedMs" }
            require(sizeBytes >= 0) { "sizeBytes must be non-negative, got $sizeBytes" }
        }
    }

    /**
     * 排序后的淘汰候选：队首最先该被淘汰（最冷；同冷按键字典序最前）。
     * 输入表不被改写。
     */
    fun order(entries: List<Entry>): List<Entry> =
        entries.sortedWith(compareBy({ it.lastUsedMs }, { it.key.serialize() }))

    /**
     * 取最冷的前 [n] 个；n ≤0 返回空表，n 超过候选数返回全表（不抛越界）。
     */
    fun coldest(entries: List<Entry>, n: Int): List<Entry> {
        if (n <= 0) return emptyList()
        return order(entries).take(n)
    }
}
