package io.legado.app.core.readingtime.fold

/**
 * 一段待归集阅读时长的原始记录（时长归集输入）。
 *
 * 为什么起止时刻分开传：跨零点归集要按本地日界切分，只有起止两端才能算出落在每个自然日
 * 的份额；单传时长会丢掉跨日归属。时刻为 UTC epoch，本地偏移由归集入参统一给。
 *
 * @param sourceId 记录来源标识（通常为会话 id）；归集留痕与回源对账用
 * @param bookId 书籍标识；归集按「书 + 本地自然日」双维分组
 * @param startMs 开始时刻纪元毫秒（UTC epoch）
 * @param endMs 结束时刻纪元毫秒；早于 [startMs] 判负时长，钳 0 并留痕
 */
data class FoldRecord(
    val sourceId: String,
    val bookId: String,
    val startMs: Long,
    val endMs: Long,
)
