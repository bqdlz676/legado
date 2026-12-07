package io.legado.app.core.search.service

/**
 * 检索历史：最近优先的有容量去重队列（纯内存，无 IO、无持久化）。
 *
 * 〔口径〕
 * - [push]：先去掉同名旧记录，再插到最前；重复搜索同一句不会占两个槽位；
 * - 超容量时淘汰最旧的一条（队尾）；
 * - 空白串不入队，避免历史里塞空格；
 * - [all] 返回副本，顺序为最近在前；外部改返回值不影响内部队列。
 *
 * 〔边界〕容量小于 1 钳为 1，保证队列永远有一个槽位；本件不读时钟，「新旧」只按入队
 * 顺序，不记时间戳。
 */
class SearchHistory(capacity: Int = 20) {

    /** 有效容量；下限 1。 */
    private val capacity: Int = capacity.coerceAtLeast(1)

    /** 保序映射：键为检索词，值占位；插入顺序即新旧顺序，队首最新。 */
    private val entries = LinkedHashMap<String, Unit>()

    /** 入队：去重前置，超容淘汰队尾；空白串忽略。 */
    fun push(q: String) {
        val query = q.trim()
        if (query.isEmpty()) return
        entries.remove(query)
        // 去重后插到队首（最近在前）：LinkedHashMap 无前置插入，按新序重建映射。
        val rebuilt = LinkedHashMap<String, Unit>()
        rebuilt[query] = Unit
        entries.forEach { (k, v) -> rebuilt[k] = v }
        entries.clear()
        entries.putAll(rebuilt)
        while (entries.size > capacity) {
            val oldest = entries.keys.first()
            entries.remove(oldest)
        }
    }

    /** 全部历史，最近在前；返回拷贝。 */
    fun all(): List<String> = entries.keys.toList()

    /** 清空历史。 */
    fun clear() {
        entries.clear()
    }
}
