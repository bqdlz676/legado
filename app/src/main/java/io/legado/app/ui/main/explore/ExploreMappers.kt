package io.legado.app.ui.main.explore

/**
 * 发现页纯 JVM 映射层：书架 / 分组 / 书源原始行 → 页面模型。
 *
 * 本子域不碰 Room 实体、Context、协程与 Compose；接入层把 DAO 读出的实体摊平成
 * [BookRow] / [GroupRow] / [SourceRow] 后交给这里换算，便于纯 JVM 单测逐条核对。
 */

/** 书架书籍摊平行（接入层由 Book 实体映射，字段口径与 books 表一致）。 */
data class BookRow(
    val bookUrl: String,
    val name: String,
    val author: String,
    /** 分组位掩码（books.group）。 */
    val group: Long,
    val durChapterIndex: Int,
    val totalChapterNum: Int,
    val durChapterTitle: String?,
    val durChapterTime: Long,
)

/** 分组摊平行（book_groups 表）。 */
data class GroupRow(
    val groupId: Long,
    val name: String,
    val order: Int,
)

/** 书源摊平行（book_sources_part 视图）。 */
data class SourceRow(
    val enabled: Boolean,
    val enabledExplore: Boolean,
    val lastUpdateTime: Long,
)

/** 映射层纯函数集合；无状态，单测直接调用。 */
object ExploreMappers {

    /** 章节口径进度：已读到的章序 / 总章数；总章数未知时回落 0（未读）。 */
    fun progressOf(durChapterIndex: Int, totalChapterNum: Int): Float {
        if (totalChapterNum <= 0) return 0f
        return ((durChapterIndex + 1).toFloat() / totalChapterNum).coerceIn(0f, 1f)
    }

    /** 进度文案：未读 / 百分比。 */
    fun percentText(progress: Float): String =
        if (progress <= 0f) "未读" else "${(progress * 100).toInt()}%"

    /** 书名兜底：空白视为「无名卷」；作者兜底「佚名」。 */
    fun displayTitle(raw: String?): String = raw?.takeIf { it.isNotBlank() } ?: "无名卷"

    fun displayAuthor(raw: String?): String = raw?.takeIf { it.isNotBlank() } ?: "佚名"

    /** 单本书 → 继续阅读条目；章节标题缺省回退「未起读」。 */
    fun toContinueReadingBook(row: BookRow): ContinueReadingBook {
        val progress = progressOf(row.durChapterIndex, row.totalChapterNum)
        return ContinueReadingBook(
            bookUrl = row.bookUrl,
            title = displayTitle(row.name),
            author = displayAuthor(row.author),
            chapterText = row.durChapterTitle?.takeIf { it.isNotBlank() } ?: "未起读",
            progress = progress,
            percentText = percentText(progress),
            latestChapterTime = row.durChapterTime,
        )
    }

    /**
     * 继续阅读列表：按最近阅读时间倒序，取前 [max] 条；空白书名条目不丢弃（兜底名承接）。
     */
    fun continueReading(books: List<BookRow>, max: Int = 5): List<ContinueReadingBook> =
        books.asSequence()
            .sortedByDescending { it.durChapterTime }
            .take(max)
            .map { toContinueReadingBook(it) }
            .toList()

    /** 书籍是否落在某用户分组：位掩码按 groupId 命中。 */
    fun belongsToGroup(groupMask: Long, groupId: Long): Boolean =
        groupId > 0L && (groupMask and groupId) > 0L

    /**
     * 分组区块装配：
     * - 只保留有书的分组（空分组整区不留空壳）；
     * - 分组按 order 升序；组内书按最近阅读时间倒序，取前 [maxBooksPerGroup] 本；
     * - 分组名 / 书名空白由展示兜底承接。
     */
    fun buildGroups(
        groups: List<GroupRow>,
        books: List<BookRow>,
        maxBooksPerGroup: Int = 3,
    ): List<ShelfGroupCard> {
        return groups
            .sortedBy { it.order }
            .map { group ->
                val inGroup = books
                    .filter { belongsToGroup(it.group, group.groupId) }
                    .sortedByDescending { it.durChapterTime }
                val cards = inGroup.take(maxBooksPerGroup).map {
                    ShelfGroupBook(
                        bookUrl = it.bookUrl,
                        title = displayTitle(it.name),
                        author = displayAuthor(it.author),
                    )
                }
                ShelfGroupCard(
                    groupId = group.groupId,
                    name = displayTitle(group.name),
                    bookCount = inGroup.size,
                    books = cards,
                )
            }
            .filter { it.bookCount > 0 }
    }

    /** 书源摘要：启用数 / 可发现数 / 最近更新时间（无记录为 0）。 */
    fun sourceSummary(sources: List<SourceRow>): SourceSummary {
        val enabled = sources.filter { it.enabled }
        val latest = enabled.maxOfOrNull { it.lastUpdateTime } ?: 0L
        return SourceSummary(
            enabledSourceCount = enabled.size,
            enabledExploreCount = enabled.count { it.enabledExplore },
            latestUpdateTime = latest,
        )
    }

    /**
     * 页级空态裁决：书架真的一本书都没有（继续阅读空、分组也空）才落整页空态；
     * 有书但某一子区为空时，只隐藏该子区，不整页判空。
     */
    fun isPageEmpty(continueReading: List<ContinueReadingBook>, groups: List<ShelfGroupCard>): Boolean =
        continueReading.isEmpty() && groups.isEmpty()
}
