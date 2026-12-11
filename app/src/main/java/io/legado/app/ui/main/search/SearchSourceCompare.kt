package io.legado.app.ui.main.search

import io.legado.app.data.entities.SearchBook
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 落文 · 换源半屏书目-多源对比模型（纯 JVM，可单测）
 *
 * 数据来源：本轮检索累积的 [SearchBook] 实体（未走条目归并前的原始副本），按
 * 「书名::作者」归组，组内按书源键归集；测速耗时取自 [SourceSpeedboard] 本轮实测值。
 * 本件不碰网络 / DAO，书源缺失 / 字段空白全部安全兜底，不抛异常、不留白。
 */

/**
 * 同一本书在单个书源上的对比条目。
 *
 * @param sourceKey 书源键（书源 URL）；半屏点选与回源按此定位
 * @param sourceName 书源显示名；空白回落键尾段
 * @param elapsedMs 本轮实测首结果耗时（ms）；null = 该源本轮尚未回源
 * @param chapterCount 章节数（源章节字数口径，-1 = 源未给）
 * @param latestChapter 最新章节标题；无则 null
 * @param updateTime 书目最后更新时间（ms）；0 = 源未给
 * @param completeness 结果完整度分值（0..3）
 * @param matchedCount 该源在本书组内命中的副本数（同源多副本兜底）
 * @param arrived 本轮是否已回源（耗时非空）
 */
data class SourceCompareEntry(
    val sourceKey: String,
    val sourceName: String,
    val elapsedMs: Long?,
    val chapterCount: Int,
    val latestChapter: String?,
    val updateTime: Long,
    val completeness: Int,
    val matchedCount: Int,
    val arrived: Boolean,
)

/**
 * 换源半屏状态：一本书的全部候选源 + 系统推荐源 + 当前选中源。
 *
 * @param bookKey 组键（书名::作者，归一化小写）
 * @param title 书名（组内正本标题）
 * @param author 作者
 * @param entries 候选源条目，已按优选口径排好序
 * @param recommendedKey 推荐源键（最快且章节最全）；无源时 null
 * @param selectedKey 当前选中源键；默认落推荐源，用户点选后随动
 */
data class SourceCompareSheetState(
    val bookKey: String,
    val title: String,
    val author: String,
    val entries: List<SourceCompareEntry>,
    val recommendedKey: String?,
    val selectedKey: String?,
)

/** 书目-多源对比归集器：实体列表 → 半屏状态。纯函数，不持有外部状态。 */
object SourceCompareBuilder {

    /** 组键归一化：书名::作者，去空白转小写；任一侧空白仍可成键，不抛异常。 */
    fun bookKey(name: String, author: String): String =
        "${name.trim().lowercase(Locale.getDefault())}::${author.trim().lowercase(Locale.getDefault())}"

    /**
     * 完整度分值（0..3）：最新章节标题、章节字数、总字数各计 1。
     * 为什么用这三项：搜索结果实体不带目录章节列表，这三项是源回执里能直接观测到的
     * 「书目是否齐全」代理信号；缺项记 0，不臆造章节数。
     */
    fun completenessOf(book: SearchBook): Int {
        var score = 0
        if (!book.latestChapterTitle.isNullOrBlank()) score += 1
        if (book.chapterWordCount > 0) score += 1
        if (!book.wordCount.isNullOrBlank()) score += 1
        return score
    }

    /**
     * 按组键构造半屏状态；组内无副本返回 null（调用方按无源兜底，不造空壳半屏）。
     *
     * 同源多副本归并口径：章节数取最大值、最新章节取首个非空、更新时间取最大值、
     * 完整度取最大值、命中副本数累加；测速耗时取测速榜该源本轮实测值。
     */
    fun build(
        books: List<SearchBook>,
        board: SourceSpeedboard,
        targetKey: String,
    ): SourceCompareSheetState? {
        val group = books.filter { bookKey(it.name, it.author) == targetKey }
        if (group.isEmpty()) return null

        val entries = group
            .groupBy { it.origin.ifBlank { it.originName.ifBlank { it.bookUrl } } }
            .map { (origin, copies) ->
                val first = copies.first()
                SourceCompareEntry(
                    sourceKey = origin,
                    sourceName = first.originName.ifBlank { origin },
                    elapsedMs = board.elapsedOf(origin),
                    chapterCount = copies.maxOfOrNull { it.chapterWordCount } ?: -1,
                    latestChapter = copies.firstOrNull { !it.latestChapterTitle.isNullOrBlank() }
                        ?.latestChapterTitle,
                    updateTime = copies.maxOfOrNull { it.time } ?: 0L,
                    completeness = copies.maxOfOrNull { completenessOf(it) } ?: 0,
                    matchedCount = copies.size,
                    arrived = board.elapsedOf(origin) != null,
                )
            }
            .let { SourcePicker.pickOrdered(it) }

        val recommended = entries.firstOrNull()?.sourceKey
        val title = group.first().name
        val author = group.first().author
        return SourceCompareSheetState(
            bookKey = targetKey,
            title = title,
            author = author,
            entries = entries,
            recommendedKey = recommended,
            selectedKey = recommended,
        )
    }
}

/**
 * 候选源优选：默认选中「更新最快且章节最全」的源。
 *
 * 排序口径（主键到次键）：
 * 1. 本轮实测耗时升序（未回源沉底，耗时视为无穷大）；
 * 2. 完整度分值降序；
 * 3. 章节数降序；
 * 4. 源显示名字典序（确定性兜底，避免同分行序抖动）。
 */
object SourcePicker {

    /** 按优选口径排序；空入参原样返回。 */
    fun pickOrdered(entries: List<SourceCompareEntry>): List<SourceCompareEntry> {
        if (entries.isEmpty()) return entries
        return entries.sortedWith(
            compareBy<SourceCompareEntry> { it.elapsedMs ?: Long.MAX_VALUE }
                .thenByDescending { it.completeness }
                .thenByDescending { it.chapterCount }
                .thenBy { it.sourceName },
        )
    }

    /** 取优选首项；无源返回 null。 */
    fun pick(entries: List<SourceCompareEntry>): SourceCompareEntry? =
        pickOrdered(entries).firstOrNull()
}

/** 半屏文案 / 格式化兜底：耗时与更新时间的展示口径收口在此，Compose 不另写格式串。 */
object SourceCompareFormat {

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

    /** 耗时文案：<1s 显毫秒，≥1s 显一位小数秒；未回源显兜底。 */
    fun elapsedLabel(elapsedMs: Long?): String {
        if (elapsedMs == null) return "未回源"
        if (elapsedMs < 1000L) return "${elapsedMs}ms"
        return String.format(Locale.US, "%.1fs", elapsedMs / 1000.0)
    }

    /** 更新时间文案：时间戳 ≤ 0 显「时间未知」，否则按 yyyy-MM-dd HH:mm。 */
    fun updateLabel(updateTime: Long): String =
        if (updateTime <= 0L) "时间未知" else dateFormat.format(Date(updateTime))

    /** 章节数文案：-1 显「章节未知」，否则显「N 章」。 */
    fun chapterLabel(chapterCount: Int): String =
        if (chapterCount < 0) "章节未知" else "${chapterCount} 章"

    /** 完整度档位文案：3 高 / 2 中 / 其余低。 */
    fun completenessLabel(completeness: Int): String = when (completeness) {
        3 -> "完整度高"
        2 -> "完整度中"
        else -> "完整度低"
    }
}
