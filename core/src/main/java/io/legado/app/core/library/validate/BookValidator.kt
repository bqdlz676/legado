package io.legado.app.core.library.validate

import io.legado.app.core.library.model.BookMeta

/**
 * 校验书籍元数据：身份字段非空、规模字段不越硬上限。
 *
 * 复用 [SourceVerdict] 同一套封闭结论：通过落 [SourceVerdict.Ok]，违例落
 * [SourceVerdict.Reject] 并附可读理由。规则逐条收集，不首错即返。
 *
 * 规则清单：
 * - [BookMeta.title] 去空白后非空；
 * - [BookMeta.sourceUrl] 去空白后非空（来源缺失是断链候选，此处先拦空值）；
 * - [BookMeta.chapterCount] 不超 [CHAPTER_LIMIT]（100000）；
 * - [BookMeta.wordCount] 不超 [WORD_LIMIT]（5000 万）。
 *
 * 边界口径：负的字数 / 章数由 model 层 [sanitized] 归 0，本件只判上限不判负值；
 * 理由文案面向展示层，中文可读，不抛异常、不静默降级。
 */
fun validate(meta: BookMeta): SourceVerdict {
    val reasons = mutableListOf<String>()

    if (meta.title.isBlank()) {
        reasons += "书籍标题不可为空"
    }
    if (meta.sourceUrl.isBlank()) {
        reasons += "书籍来源地址不可为空"
    }
    if (meta.chapterCount > CHAPTER_LIMIT) {
        reasons += "章节数 ${meta.chapterCount} 超上限（$CHAPTER_LIMIT）"
    }
    if (meta.wordCount > WORD_LIMIT) {
        reasons += "字数 ${meta.wordCount} 超上限（5000 万）"
    }

    return if (reasons.isEmpty()) SourceVerdict.Ok else SourceVerdict.Reject(reasons)
}

/** 章数硬上限：超出视为目录数据损坏或跨书串库，拦截进驳回清单。 */
private const val CHAPTER_LIMIT: Int = 100_000

/** 字数硬上限：5000 万字，超出视为字数字段采集错误。 */
private const val WORD_LIMIT: Int = 50_000_000
