// CiteDate: 访问日期；month/day 为 0 表示该分量未知，用整数三元组避免引入 java.time
package io.legado.app.core.citeformat.model

// year=公元年（0=未知），month=月份 1..12（0=未知），day=日 1..31（0=未知）
data class CiteDate(
    val year: Int,
    val month: Int,
    val day: Int
)
