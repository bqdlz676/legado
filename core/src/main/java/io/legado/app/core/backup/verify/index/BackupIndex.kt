package io.legado.app.core.backup.verify.index

/**
 * 内存备份索引：按书 id 与产生时刻建索引；add / remove / 查询，禁文件 IO。
 *
 * 为什么按书 id 分桶：历史备份反查最常见的入口是「某本书的历次备份」，id 分桶把该书
 * 条目收敛到一张小表；时刻排序交给 [IndexSort]，本件只负责登记与摘除。本件不读时钟、
 * 不落盘、不联网；条目是不可变快照，登记后外部改不到表内对象。
 */
class BackupIndex {

    private val byBookId = LinkedHashMap<String, MutableList<BackupEntry>>()

    /**
     * 登记一条备份。完全相同的条目（六字段全等）重复登记幂等，不重复入表。
     *
     * @return 新入表返回 true；重复条目被忽略返回 false。
     */
    fun add(entry: BackupEntry): Boolean {
        val bucket = byBookId.getOrPut(entry.bookId) { mutableListOf() }
        if (bucket.any { sameEntry(it, entry) }) return false
        bucket += entry
        return true
    }

    /** 摘除一条完全相同的条目；存在返回 true，不存在返回 false。 */
    fun remove(entry: BackupEntry): Boolean {
        val bucket = byBookId[entry.bookId] ?: return false
        val removed = bucket.removeAll { sameEntry(it, entry) }
        if (bucket.isEmpty()) byBookId.remove(entry.bookId)
        return removed
    }

    /** 摘除某书全部备份；返回被摘除的条目列表。 */
    fun removeByBookId(bookId: String): List<BackupEntry> =
        byBookId.remove(bookId).orEmpty().toList()

    /** 取某书全部备份；未登记返回空表。 */
    fun byBookId(bookId: String): List<BackupEntry> =
        byBookId[bookId].orEmpty().toList()

    /** 索引内全部条目（登记顺序）。 */
    fun all(): List<BackupEntry> = byBookId.values.flatten()

    /** 条目总数。 */
    fun size(): Int = byBookId.values.sumOf { it.size }

    /** 索引是否为空。 */
    fun isEmpty(): Boolean = byBookId.isEmpty()

    private fun sameEntry(a: BackupEntry, b: BackupEntry): Boolean =
        a.bookId == b.bookId && a.title == b.title && a.chapterCount == b.chapterCount &&
            a.createdAtMs == b.createdAtMs && a.volumeIndex == b.volumeIndex && a.sizeBytes == b.sizeBytes
}
