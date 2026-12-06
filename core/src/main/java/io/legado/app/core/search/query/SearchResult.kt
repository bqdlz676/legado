package io.legado.app.core.search.query

import io.legado.app.core.search.index.SearchDoc
import io.legado.app.core.search.index.Tokenizer

/**
 * 一条检索命中结果（纯数据载体）。
 *
 * @param docId 命中文档 id，与倒排表键一致
 * @param bookId 归属书籍 id
 * @param chapterIndex 章节序号
 * @param snippet 截取的正文片段；坐标为片段内 0 起始下标
 * @param highlights 片段内需高亮的区间，半开语义用 Kotlin [IntRange] 闭区间表示，
 *        已合并去重叠、不越出片段边界
 */
data class SearchHit(
    val docId: String,
    val bookId: String,
    val chapterIndex: Int,
    val snippet: String,
    val highlights: List<IntRange>,
)

/**
 * 由文档 + 命中词项构造命中结果：切片段、算高亮区间。
 *
 * 〔片段口径〕以首个命中位置为中心，前后各扩 [radius] 字符，两端钳进正文边界；
 * 无任何命中时取正文开头一段。[radius] 负值钳为 0。
 *
 * 〔区间口径〕归一化是逐字符映射、长度不变，原文与归一化串下标一一对应，因此命中位置
 * 在归一化串上查到后可直接映射回原文片段。高亮区间全部换算为片段内本地坐标，先按起点
 * 排序，再把相交区间合并，保证不重叠；区间终点钳在片段末尾之内，不越界。
 */
fun toHit(doc: SearchDoc, terms: List<String>, radius: Int = 30): SearchHit {
    val raw = doc.text
    if (raw.isEmpty()) {
        return SearchHit(doc.id, doc.bookId, doc.chapterIndex, "", emptyList())
    }
    val normalized = Tokenizer.normalize(raw)
    val r = radius.coerceAtLeast(0)

    val hit = firstHit(normalized, terms)
    val snippetStart: Int
    val snippetEnd: Int
    if (hit != null) {
        snippetStart = (hit.start - r).coerceAtLeast(0)
        snippetEnd = (hit.start + hit.termLength + r).coerceAtMost(raw.length)
    } else {
        snippetStart = 0
        snippetEnd = (2 * r + 1).coerceAtMost(raw.length)
    }

    val snippet = raw.substring(snippetStart, snippetEnd)
    val highlights = collectHighlights(normalized, terms, snippetStart, snippetEnd, snippet.length)

    return SearchHit(doc.id, doc.bookId, doc.chapterIndex, snippet, highlights)
}

/** 首个命中：起始下标 + 命中词项长度；未命中返回 null。 */
private data class Hit(val start: Int, val termLength: Int)

/** 返回首个命中词项；未命中返回 null。 */
private fun firstHit(text: String, terms: List<String>): Hit? {
    for (term in terms) {
        if (term.isEmpty()) continue
        val idx = text.indexOf(term)
        if (idx >= 0) return Hit(idx, term.length)
    }
    return null
}

/** 收集片段范围内的高亮区间，合并相交、钳出边界。 */
private fun collectHighlights(
    text: String,
    terms: List<String>,
    snippetStart: Int,
    snippetEnd: Int,
    snippetLength: Int,
): List<IntRange> {
    if (snippetLength == 0) return emptyList()
    val rawRanges = mutableListOf<IntRange>()
    for (term in terms) {
        if (term.isEmpty()) continue
        var idx = text.indexOf(term, snippetStart)
        while (idx in snippetStart until snippetEnd) {
            val localStart = idx - snippetStart
            val localEnd = (idx + term.length - snippetStart - 1).coerceAtMost(snippetLength - 1)
            if (localStart <= localEnd) {
                rawRanges += localStart..localEnd
            }
            idx = text.indexOf(term, idx + term.length)
        }
    }
    return mergeOverlapping(rawRanges)
}

/** 按起点排序后合并相交区间；首尾相接但不相交的区间保留分开。 */
private fun mergeOverlapping(ranges: List<IntRange>): List<IntRange> {
    if (ranges.isEmpty()) return emptyList()
    val sorted = ranges.sortedBy { it.first }
    val merged = mutableListOf<IntRange>()
    var current = sorted.first()
    for (range in sorted.drop(1)) {
        current = if (range.first <= current.last) {
            current.first..maxOf(current.last, range.last)
        } else {
            merged += current
            range
        }
    }
    merged += current
    return merged
}
