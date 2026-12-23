package io.legado.app.ui.book.read.ink

/**
 * 高亮 / 笔记纯裁决逻辑（对账 N01 创建、N03 批注编辑、N04 删除）。
 *
 * 存储口径：复用既有 `BookHighlight` 实体与 `ReadBook.addHighlight / updateHighlight /
 * removeHighlight` 链路，不新建表；本件只做区间校验、批注归一、摘录截断与分组裁决，
 * 不碰 DAO / 引擎 span。
 *
 * 通道限制：选区捕获依赖 N05 文字选择通道（引擎未提供），本件的草稿入参由壳层
 * 当前页快照 provisional 装填；正文底色 span 挂载依赖引擎排版层（见阻塞清单2）。
 */

/** 壳内高亮笔记条目（与 `BookHighlight` 对齐的只读快照，去掉实体Parcel/依赖）。 */
data class HighlightNoteEntry(
    val time: Long,
    val chapterIndex: Int,
    val chapterName: String,
    val bookText: String,
    val note: String,
) {
    /** 是否携带批注（备注非空白）。 */
    val hasNote: Boolean get() = note.isNotBlank()
}

/** 新建 / 编辑草稿：区间与摘录来自选区或当前页快照，批注为用户输入。 */
data class HighlightDraft(
    val chapterIndex: Int,
    val chapterPos: Int,
    val chapterPosEnd: Int,
    val chapterName: String,
    val bookText: String,
    val note: String,
)

object InkHighlightNoteCore {

    /** 摘录展示截断上限（字符），与书签摘要口径一致。 */
    const val EXCERPT_MAX = 46

    /** 区间合法：起点 ≥ 0，终点大于起点。 */
    fun isValidRange(posStart: Int, posEnd: Int): Boolean =
        posStart >= 0 && posEnd > posStart

    /** 批注归一：去首尾空白；空白批注允许保存（仅高亮无备注）。 */
    fun normalizeNote(raw: String?): String = raw?.trim().orEmpty()

    /** 摘录截断：超长按上限截掉末位并补省略号；空白落空串。 */
    fun excerpt(raw: String?): String {
        val text = raw?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        if (text.isEmpty()) return ""
        return if (text.length > EXCERPT_MAX) text.take(EXCERPT_MAX - 1) + "…" else text
    }

    /**
     * 草稿可落库裁决：区间合法且摘录非空白；批注可空。
     */
    fun canSave(draft: HighlightDraft): Boolean =
        isValidRange(draft.chapterPos, draft.chapterPosEnd) &&
            excerpt(draft.bookText).isNotEmpty()

    /** 按章聚合条目；章序保留清单首次出现顺序。 */
    fun groupByChapter(entries: List<HighlightNoteEntry>): Map<Int, List<HighlightNoteEntry>> {
        val groups = LinkedHashMap<Int, MutableList<HighlightNoteEntry>>()
        entries.forEach { entry ->
            groups.getOrPut(entry.chapterIndex) { mutableListOf() }.add(entry)
        }
        return groups
    }

    /** 批注回写后生成新条目快照（时间戳沿用原条目，不改实体主键）。 */
    fun withNote(entry: HighlightNoteEntry, note: String): HighlightNoteEntry =
        entry.copy(note = normalizeNote(note))
}
