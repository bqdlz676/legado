package io.legado.app.core.compare

/**
 * 对照选择器单选项（不可变纯数据）。
 *
 * @param id 配对编号（定位段落文件用）。
 * @param title 选择器横条上展示的对照书名（去扩展名）。
 * @param compareBook 对照书完整文件名（装载 / 气泡文案回源用）。
 */
data class CompareOption(
    val id: String,
    val title: String,
    val compareBook: String,
)

/**
 * 对照书选择器纯决策：给定目录与当前原书，算出当前章可切换的对照书目。
 *
 * 匹配口径：目录条目的原书名与当前原书按完整文件名或去扩展名标题相等即命中；
 * 当前原书标识为空、目录为空、无命中时返回空列表，上层据此落
 * [CompareTokens.NO_COMPARE_COPY] 兜底态，不猜默认对照书。
 */
object CompareSelector {

    /**
     * 取当前章可对照的选项列表（保持目录行序，按对照书名去重）。
     *
     * @param catalog 已解析的对照目录。
     * @param sourceBook 当前阅读的原书文件名（可为空标识）。
     * @return 可点选的对照书选项；无可对照时为空列表。
     */
    fun options(catalog: List<ParallelEntry>, sourceBook: String): List<CompareOption> {
        if (sourceBook.isBlank() || catalog.isEmpty()) return emptyList()
        val sourceTitle = ParallelCatalog.displayTitle(sourceBook)
        val seen = mutableSetOf<String>()
        val result = mutableListOf<CompareOption>()
        catalog.forEach { entry ->
            val hit = entry.sourceBook == sourceBook ||
                ParallelCatalog.displayTitle(entry.sourceBook) == sourceTitle
            if (!hit) return@forEach
            if (!seen.add(entry.compareBook)) return@forEach
            result += CompareOption(
                id = entry.id,
                title = ParallelCatalog.displayTitle(entry.compareBook),
                compareBook = entry.compareBook,
            )
        }
        return result
    }

    /** 是否存在可对照书目；选择器据此决定出横条还是兜底文案。 */
    fun hasOptions(catalog: List<ParallelEntry>, sourceBook: String): Boolean =
        options(catalog, sourceBook).isNotEmpty()
}
