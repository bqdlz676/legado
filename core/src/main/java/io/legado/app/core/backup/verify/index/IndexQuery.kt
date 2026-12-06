package io.legado.app.core.backup.verify.index

/**
 * 检索条件：按书 id / 时间段 / 大小阈值过滤；条件为空表示该维度不限。
 *
 * 为什么空条件显式放 null 而不是默认极值：默认极值（0 / Long.MAX_VALUE）会把
 * 「不限」与「边界值」混在一起；null 即开口区间，查询语义一眼可读，边界兜底集中在
 * [matches] 一处。
 *
 * @param bookId 书 id；null 或空白串表示不限书。
 * @param fromMs 产生时刻下界（含）；null 表示不设下界。
 * @param toMs 产生时刻上界（含）；null 表示不设上界。
 * @param minSizeBytes 体积下界（含）；null 表示不设下界。
 * @param maxSizeBytes 体积上界（含）；null 表示不设上界。
 */
data class IndexQuery(
    val bookId: String? = null,
    val fromMs: Long? = null,
    val toMs: Long? = null,
    val minSizeBytes: Long? = null,
    val maxSizeBytes: Long? = null,
) {

    /** 条目是否满足全部非空条件。 */
    fun matches(entry: BackupEntry): Boolean {
        if (!bookId.isNullOrBlank() && entry.bookId != bookId) return false
        if (fromMs != null && entry.createdAtMs < fromMs) return false
        if (toMs != null && entry.createdAtMs > toMs) return false
        // 上下界同时在场且颠倒：区间为空，没有条目可落。
        if (fromMs != null && toMs != null && fromMs > toMs) return false
        if (minSizeBytes != null && entry.sizeBytes < minSizeBytes) return false
        if (maxSizeBytes != null && entry.sizeBytes > maxSizeBytes) return false
        if (minSizeBytes != null && maxSizeBytes != null && minSizeBytes > maxSizeBytes) return false
        return true
    }

    /** 按条件过滤列表；空条件返回原列表内容（新表，不改入参）。 */
    fun filter(entries: List<BackupEntry>): List<BackupEntry> = entries.filter { matches(it) }

    companion object {
        /** 全不限条件。 */
        val ALL: IndexQuery = IndexQuery()
    }
}
