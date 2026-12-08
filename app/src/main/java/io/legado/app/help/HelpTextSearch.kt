package io.legado.app.help

/**
 * 扫出查询词在文本中的命中区间；大小写不敏感、命中后从段尾继续。
 * 为什么非重叠：同一字符不重复进多个高亮区间，重叠匹配会让一段文字被叠加标注。
 */
internal fun findTextRanges(text: String, query: String): List<IntRange> {
    if (query.isBlank()) return emptyList()
    return buildList {
        var startIndex = 0
        while (startIndex < text.length) {
            val index = text.indexOf(query, startIndex, ignoreCase = true)
            if (index < 0) break
            add(index until index + query.length)
            startIndex = index + query.length
        }
    }
}
