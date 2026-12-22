package io.legado.app.ui.book.read.ink

/**
 * D20 横排目录 · 面板装配纯逻辑（交付 3 接线）。
 *
 * 宿主章节列表（ReadBook / BookChapter）属数据域，本层不直接引用；宿主把
 * 序号 / 标题 / 已读标记折成 [RawChapter] 灌入，本层映射为目录条目 [TocChapter]。
 * 页码在壳层无逐章页码真值，统一记 `-1`（缺页兜底，面板不显示页码位）。
 */
object D20TocPanelModel {

    /** 宿主灌入的目录原始行：序号、标题、是否已读、页码（缺页记 -1，默认缺页兜底）。 */
    data class RawChapter(
        val index: Int,
        val title: String,
        val read: Boolean,
        val page: Int = -1,
    )

    /**
     * 装配目录条目列表。
     * 标题空白兜底「第 N 章」；序号越界 / 负数由调用方保证，本处只做标题清洗。
     */
    fun build(rows: List<RawChapter>): List<TocChapter> = rows.map { row ->
        val safeTitle = row.title.trim().ifEmpty { "第 ${row.index + 1} 章" }
        TocChapter(
            index = row.index,
            title = safeTitle,
            page = row.page,
            read = row.read,
        )
    }

    /** 已读条目数（角标 / 朱砂点计数）。 */
    fun readCount(entries: List<TocChapter>): Int = entries.count { it.read }

    /** 目录是否为空；空态由面板走既有 InkEmptyState 兜底，不出空白列表。 */
    fun isEmpty(entries: List<TocChapter>): Boolean = entries.isEmpty()
}
