package io.legado.app.core.host.progressmerge.record

/**
 * 一台设备在一次同步批次里上报的记录集合。
 *
 * @property deviceId 来源设备标识；空白由过滤器判非法。
 * @property version 批次版本号；写回前用于乐观并发校验（版本已变则拒绝覆写）。
 * @property records 本批记录；对外只读快照，外部改返回值不回写内部。
 */
data class RecordBundle(
    val deviceId: String,
    val version: Long,
    val records: List<ProgressRecord>,
) {
    /** 本批是否无记录。 */
    fun isEmpty(): Boolean = records.isEmpty()

    /** 取某书在本批的记录；未命中返回空表，不抛异常。 */
    fun recordsFor(bookId: String): List<ProgressRecord> =
        records.filter { it.normalizedBookId == bookId.trim() }
}
