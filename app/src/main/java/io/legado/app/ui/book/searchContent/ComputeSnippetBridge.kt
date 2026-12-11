package io.legado.app.ui.book.searchContent

import io.legado.app.core.compute.SearchSnippetBuilder
import io.legado.app.core.compute.SnippetHitRange
import io.legado.app.core.compute.SnippetResult

/**
 * 检索片段桥（core `SearchSnippetBuilder` 的书内搜索接线件）。
 *
 * 分工（不另起一套上下文窗口算法）：
 *  - 命中前后留多少字、跨段怎么切、相邻命中怎么并成一段高亮、超上限怎么收窄补省略号，全部在
 *    core [SearchSnippetBuilder] 纯内核内完成；本桥只把书内搜索的单条命中包成 [SnippetHitRange]，
 *    取回首条片段的文本与片段内高亮下标。
 *  - 内核 `InsufficientData`（正文空 / 命中越界 / 参数非法）或片段为空时回落 `null`，交调用方
 *    走既有固定 ±20 字窗口兜底；本桥不猜默认上下文、不伪造高亮区间。
 *  - 下标口径：返回的高亮起点对齐片段文本，交给 `SearchResult.queryIndexInResult`，
 *    Compose 行内按该真实偏移描色；本桥不拼 HTML、不改配色 / 下划线样式。
 */
object ComputeSnippetBridge {

    /**
     * 围绕单个命中切上下文片段。
     *
     * @param body 章节正文（字符序列口径，与命中下标同基准）。
     * @param hitStart 命中起始下标（含，对齐 `body`）。
     * @param query 原始查询词；命中结束下标按 `hitStart + query.length` 闭包。
     * @return `(命中在片段内的起始下标, 片段文本)`；内核不可用 / 无片段时返回 `null`。
     */
    fun snippetAround(body: String, hitStart: Int, query: String): Pair<Int, String>? {
        val hitEnd = hitStart + query.length
        if (body.isEmpty() || query.isEmpty()) return null
        if (hitStart < 0 || hitEnd > body.length) return null

        val result = SearchSnippetBuilder.build(
            body = body,
            query = query,
            hits = listOf(SnippetHitRange(start = hitStart, end = hitEnd)),
        )
        val snippet = when (result) {
            is SnippetResult.Built -> result.snippets.firstOrNull()
            is SnippetResult.Merged -> result.snippets.firstOrNull()
            is SnippetResult.Truncated -> result.snippets.firstOrNull()
            is SnippetResult.InsufficientData -> null
        } ?: return null

        val highlightStart = snippet.highlights.firstOrNull()?.snippetStart ?: return null
        // 段界标记 ¶ 是给渲染层换行用的中性记号；书内搜索列表走 HTML 文案，不解析该记号，
        // 替换成等长空格：下标逐字对齐不漂移，也不在列表里露出 ¶ 字符。
        val snippetText = snippet.text.replace(SearchSnippetBuilder.PARAGRAPH_MARKER, " ")
        return highlightStart to snippetText
    }
}
