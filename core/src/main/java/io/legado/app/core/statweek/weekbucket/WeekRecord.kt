package io.legado.app.core.statweek.weekbucket

/**
 * 一段待归周的阅读时长原始记录（周桶归集输入）。
 *
 * 为什么起止时刻分开传：跨周溢出要按本地日界、周界切分，只有起止两端才能算出落在每个
 * 自然周的份额；单传时长会丢掉跨周归属。时刻为 UTC epoch，本地偏移由归集入参统一给。
 *
 * @param sourceId 记录来源标识（通常为会话 id）；归集留痕与回源对账用
 * @param bookId 书籍标识；本包按时间成周桶，bookId 仅随来源留痕，不做第二维分组
 * @param startMs 开始时刻纪元毫秒（UTC epoch）
 * @param endMs 结束时刻纪元毫秒；早于 [startMs] 判负时长，钳 0 并留痕
 */
data class WeekRecord(
    val sourceId: String,
    val bookId: String,
    val startMs: Long,
    val endMs: Long,
)
