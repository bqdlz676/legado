package io.legado.app.ui.book.searchContent

/**
 * 书内搜索命中条目（落文 Compose 壳数据模型）。
 *
 * 高亮口径：渲染层只认 [queryIndexInResult] + [queryMatchLength] 这一对真实命中偏移，
 * 不再对片段文本做二次正则 / 下标回找；偏移越界时 [highlightRange] 回落 null，
 * 行内按纯文本呈现——不拼接 HTML、不做字符串注入。
 */
data class SearchResult(
    val resultCount: Int = 0,
    val resultCountWithinChapter: Int = 0,
    val resultText: String = "",
    val chapterTitle: String = "",
    val query: String = "",
    val pageSize: Int = 0,
    val chapterIndex: Int = 0,
    val pageIndex: Int = 0,
    /** 命中起点在 [resultText] 片段内的字符下标（含，与片段文本同一把尺子）。 */
    val queryIndexInResult: Int = 0,
    /** 命中起点在章节全文内的字符下标（含，锚点回退 / 方向过滤用）。 */
    val queryIndexInChapter: Int = 0,
    val isRegex: Boolean = false,
    val contentAnchor: ContentSearchAnchor? = null,
    /** true=命中落在章节名前缀内（章节名命中）；false=正文命中。 */
    val isTitleHit: Boolean = false,
    /** 命中词在片段内的字符长度；<=0 时按 [query].length 兜底。 */
    val queryMatchLength: Int = 0,
) {

    /**
     * 命中在片段内的闭合区间。起点为负、长度非正、越出片段长度时返回 null——
     * 渲染层据此只画纯文本，不猜测高亮位置，也不在片段里重新查下标。
     */
    val highlightRange: IntRange?
        get() {
            val start = queryIndexInResult
            val length = queryMatchLength.takeIf { it > 0 } ?: query.length
            if (start < 0 || length <= 0) return null
            val end = start + length
            if (end > resultText.length) return null
            return start until end
        }
}
