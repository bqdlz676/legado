package io.legado.app.core.bookendsheet.colophon

/**
 * 版权/版本页模型：builtAtMs 为注入时间戳（毫秒），fields 承载扩展键值对。
 * 纯数据类，不做格式化，格式化交给 ColophonFormatter。
 */
data class Colophon(
    val bookId: String,
    val title: String,
    val author: String,
    val sourceName: String,
    val versionLabel: String,
    val builtAtMs: Long,
    val fields: Map<String, String>
)
