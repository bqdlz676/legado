package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationSearchState.AnnotationEntry
import io.legado.app.core.annotate.AnnotationSearchState.HitSnippet
import io.legado.app.core.annotate.AnnotationSearchState.MatchField
import io.legado.app.core.annotate.AnnotationSearchState.MatchedAnnotation
import io.legado.app.core.annotate.AnnotationSearchState.RejectReason
import io.legado.app.core.annotate.AnnotationSearchState.SearchState

/**
 * 批注内检索器（纯函数、零内部状态、零平台依赖）。
 *
 * 为什么归 core：给定条目表与关键词，出「命中片段 + 排序 + 封闭状态」是纯规则判定；不读索引、
 * 不读时钟、不持有视图，禁 `import android.*` 与 `io.legado.app.ui.*`（纯度闸机械判红）。
 *
 * 〔匹配口径〕
 * - 大小写不敏感：关键词与字段文本均走 `lowercase()` 直接比对，不引入 `java.util.Locale`，
 *   避免不同语言环境下大小写折叠漂移；不做词边界切分，连续子串即命中。
 * - 同一字段的重叠位置各自成条；引文正文与笔记文本分别扫描，片段带字段标识与原文区间下标。
 *
 * 〔排序口径〕命中次数降序优先；次数相同按创建时间倒序；时间相同按 id 字典序升序兜底。
 * 三级键全部确定，不依赖 hash 序，同一输入两次调用结果一致（幂等、确定性）。
 *
 * 〔边界口径〕关键词空白、关键词过短、条目文本超上限落 [SearchState.Rejected]；条目表为空或无片段
 * 匹配落 [SearchState.NoHit]；命中超上限截断时回报命中总数与丢弃条数，不静默丢结果。
 */
object AnnotationSearcher {

    /**
     * 对批注条目表执行一次关键词检索。
     *
     * @param entries 待检索条目；引文正文与笔记文本均参与匹配
     * @param keyword 原始查询词；空白落 [RejectReason.BlankKeyword]，去空白后短于
     *   [AnnotationSearchState.MIN_KEYWORD_LENGTH] 落 [RejectReason.KeywordTooShort]
     * @param maxResults 保留结果上限；默认 [AnnotationSearchState.MAX_RESULTS]，截断不影响总数回报
     * @return 封闭三态：[SearchState.Hit] / [SearchState.NoHit] / [SearchState.Rejected]
     */
    fun search(
        entries: List<AnnotationEntry>,
        keyword: String,
        maxResults: Int = AnnotationSearchState.MAX_RESULTS,
    ): SearchState {
        // 空白关键词边界：无查询词可匹配，整体拒绝，不进入字段扫描。
        if (keyword.isBlank()) {
            return SearchState.Rejected(
                reason = RejectReason.BlankKeyword,
                detail = "关键词为空白，请输入要检索的批注内容",
                offendingId = null,
            )
        }

        val trimmedKeyword = keyword.trim()
        // 过短关键词边界：短于最短长度的查询噪声过大，整体拒绝，不在内核放宽匹配。
        if (trimmedKeyword.length < AnnotationSearchState.MIN_KEYWORD_LENGTH) {
            return SearchState.Rejected(
                reason = RejectReason.KeywordTooShort,
                detail = "关键词短于最短长度 ${AnnotationSearchState.MIN_KEYWORD_LENGTH}，当前 ${trimmedKeyword.length} 字",
                offendingId = null,
            )
        }

        // 文本超限边界：逐条校验引文 + 笔记合计长度；首条超限即拒绝并带回其标识，脏数据不参与匹配。
        val overLimit = entries.firstOrNull { entryTextLength(it) > AnnotationSearchState.MAX_ANNOTATION_TEXT_LENGTH }
        if (overLimit != null) {
            return SearchState.Rejected(
                reason = RejectReason.TextTooLong,
                detail = "条目文本超上限 ${AnnotationSearchState.MAX_ANNOTATION_TEXT_LENGTH} 字，请先收敛该条目文本",
                offendingId = overLimit.id.ifBlank { null },
            )
        }

        val lowerKeyword = trimmedKeyword.lowercase()
        val matched = entries.mapNotNull { entry ->
            val snippets = collectSnippets(entry.quoteText, MatchField.Quote, lowerKeyword) +
                collectSnippets(entry.noteText, MatchField.Note, lowerKeyword)
            if (snippets.isEmpty()) {
                null
            } else {
                MatchedAnnotation(entry = entry, snippets = snippets, hitCount = snippets.size)
            }
        }

        // 无命中边界：条目表为空或无任何片段匹配，回传原始关键词供空态分支展示。
        if (matched.isEmpty()) {
            return SearchState.NoHit(keyword = keyword)
        }

        val ordered = matched.sortedWith(ORDER)
        val totalCount = ordered.size
        val retained = ordered.take(maxResults)
        return SearchState.Hit(
            matches = retained,
            totalCount = totalCount,
            dropped = totalCount - retained.size,
        )
    }

    /**
     * 单字段扫描：返回关键词在字段文本上的全部命中片段（含重叠位置），下标为原文半开区间。
     *
     * @param source 字段原文；空文本直接返回空列表
     * @param field 命中所在字段，记入片段标识
     * @param lowerKeyword 已小写化的关键词；调用方保证非空且长度达标
     */
    private fun collectSnippets(
        source: String,
        field: MatchField,
        lowerKeyword: String,
    ): List<HitSnippet> {
        if (source.isEmpty()) return emptyList()
        val lowerSource = source.lowercase()
        val snippets = mutableListOf<HitSnippet>()
        var cursor = 0
        while (cursor <= lowerSource.length - lowerKeyword.length) {
            val start = lowerSource.indexOf(lowerKeyword, cursor)
            if (start < 0) break
            val end = start + lowerKeyword.length
            snippets += HitSnippet(
                field = field,
                start = start,
                end = end,
                text = source.substring(start, end),
            )
            // 游标前移一位：保留相邻重叠命中（如 "aaa" 检索 "aa" 在 0 与 1 各成一条）。
            cursor = start + 1
        }
        return snippets
    }

    /** 条目文本合计长度：引文正文 + 笔记文本，用于超上限校验。 */
    private fun entryTextLength(entry: AnnotationEntry): Int =
        entry.quoteText.length + entry.noteText.length

    /**
     * 排序键：命中次数降序 → 创建时间倒序 → id 字典序升序；三级键完全确定，结果不依赖 hash 序。
     */
    private val ORDER = compareByDescending<MatchedAnnotation> { it.hitCount }
        .thenByDescending { it.entry.createdAt }
        .thenBy { it.entry.id }
}
