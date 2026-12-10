package io.legado.app.core.shelfpin.order

// 排序键：primary 为主排序权重；secondary 为次权重（时间或热度）；bookId 作为最终兜底避免并列
data class OrderKey(
    val primary: Int,
    val secondary: Long,
    val bookId: String
)
