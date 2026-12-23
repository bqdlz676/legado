package io.legado.app.core.importsdeepen.meta

/**
 * 元数据抽取器：从文本首尾若干行按标签模式抓书名 / 作者 / 简介，纯 JVM 纯函数。
 *
 * 口径：
 * 1. 扫描顺序固定为「先头部行、后尾部行」，同段内按行序；同名候选只保留先出现的那个；
 * 2. 标签命中但取值为空，记 [MetaNote.LABEL_BLANK_VALUE]，按未命中处理；
 * 3. 任一项抓不到，字段给 [MetaResult.UNKNOWN] 兜底并打对应兜底留痕，不抛异常；
 * 4. 输入行列表可为空：三项全部兜底，留痕不含头 / 尾扫描标记。
 */
object MetaExtractor {

    /**
     * 抽取元数据。
     *
     * @param headLines 文本头部若干行（封面 / 版权页一带）；顺序即出现顺序。
     * @param tailLines 文本尾部若干行（跋 / 后记一带）；顺序即出现顺序。
     */
    fun extract(headLines: List<String>, tailLines: List<String>): MetaResult {
        val notes = mutableListOf<MetaNote>()
        if (headLines.isNotEmpty()) notes += MetaNote.HEAD_SCANNED
        if (tailLines.isNotEmpty()) notes += MetaNote.TAIL_SCANNED

        var title: String? = null
        var author: String? = null
        var intro: String? = null

        // 先头后尾拼接：head 内先出现的候选天然先于 tail，保证「先出现」口径可回源。
        for (line in headLines + tailLines) {
            if (title == null) {
                val hit = MetaRules.matchLabel(line, MetaRules.titleLabels)
                when {
                    hit == null -> Unit
                    hit.isEmpty() -> notes += MetaNote.LABEL_BLANK_VALUE
                    else -> {
                        title = hit
                        notes += MetaNote.TITLE_PICKED_FIRST
                    }
                }
            }
            if (author == null) {
                val hit = MetaRules.matchLabel(line, MetaRules.authorLabels)
                when {
                    hit == null -> Unit
                    hit.isEmpty() -> notes += MetaNote.LABEL_BLANK_VALUE
                    else -> {
                        author = hit
                        notes += MetaNote.AUTHOR_PICKED_FIRST
                    }
                }
            }
            if (intro == null) {
                val hit = MetaRules.matchLabel(line, MetaRules.introLabels)
                when {
                    hit == null -> Unit
                    hit.isEmpty() -> notes += MetaNote.LABEL_BLANK_VALUE
                    else -> {
                        intro = hit
                        notes += MetaNote.INTRO_PICKED_FIRST
                    }
                }
            }
        }

        // 兜底：抓不到 / 空值统一落「未知」并留痕；空串取值在此一并归并，口径一致。
        val titleFinal = title?.takeIf { it.isNotEmpty() }
        val authorFinal = author?.takeIf { it.isNotEmpty() }
        val introFinal = intro?.takeIf { it.isNotEmpty() }

        if (titleFinal == null) notes += MetaNote.TITLE_FALLBACK_UNKNOWN else notes += MetaNote.TITLE_FOUND
        if (authorFinal == null) notes += MetaNote.AUTHOR_FALLBACK_UNKNOWN else notes += MetaNote.AUTHOR_FOUND
        if (introFinal == null) notes += MetaNote.INTRO_FALLBACK_UNKNOWN else notes += MetaNote.INTRO_FOUND

        return MetaResult(
            title = titleFinal ?: MetaResult.UNKNOWN,
            author = authorFinal ?: MetaResult.UNKNOWN,
            intro = introFinal ?: MetaResult.UNKNOWN,
            titleUnknown = titleFinal == null,
            authorUnknown = authorFinal == null,
            introUnknown = introFinal == null,
            notes = notes.toList(),
        )
    }
}
