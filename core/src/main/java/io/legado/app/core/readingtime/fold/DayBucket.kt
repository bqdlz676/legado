package io.legado.app.core.readingtime.fold

/**
 * 某本书某一本地自然日的时长归集结果。
 *
 * 为什么按「书 + 日」成桶：书架日历、每日时长环都要同时回答「今天读了哪几本、各读多久」；
 * 桶内保留来源记录 id，便于回查哪些会话累加进了这一天。
 *
 * @param bookId 书籍标识
 * @param dayKey 本地自然日键，`yyyy-MM-dd`（按入参偏移平移后的本地墙钟）
 * @param totalMs 落入该桶的合法时长之和（毫秒）；恒 ≥ 0
 * @param sourceIds 贡献到该桶的记录来源标识，去重后按字典序排列以保证输出确定性
 */
data class DayBucket(
    val bookId: String,
    val dayKey: String,
    val totalMs: Long,
    val sourceIds: List<String>,
)
