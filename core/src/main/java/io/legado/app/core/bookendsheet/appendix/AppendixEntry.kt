package io.legado.app.core.bookendsheet.appendix

/** 附录条目：weight 为装填优先级权重，body 为正文，页数由 AppendixCapacity 计算。 */
data class AppendixEntry(
    val key: String,
    val title: String,
    val weight: Int,
    val body: String
)
