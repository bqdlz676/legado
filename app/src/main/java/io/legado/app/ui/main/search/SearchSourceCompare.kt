package io.legado.app.ui.main.search

import io.legado.app.data.entities.Book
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
 * @param bookUrl 该副本的详情 / 目录页 URL；点选后按此进入既有读书链路，空串 = 无副本可回
 * @param current 是否为书架已藏书卷当前所在源；半屏据此打「当前」标记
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
    val bookUrl: String = "",
    val current: Boolean = false,
)

/**
 * 逐源失败 / 未响应条目：本轮检索启用了但始终未回源的书源。
 *
 * @param sourceKey 书源键；空键不进清单（防御脏数据）
 * @param sourceName 书源显示名
 * @param reason 未响应原因文案（超时 / 无结果 / 源不可用的统一兜底口径）
 */
data class SourceFailureEntry(
    val sourceKey: String,
    val sourceName: String,
    val reason: String,
)

/**
 * 换源半屏状态：一本书的全部候选源 + 系统推荐源 + 当前选中源 + 未响应来源清单。
 *
 * @param bookKey 组键（书名::作者，归一化小写）
 * @param title 书名（组内正本标题）
 * @param author 作者
 * @param entries 候选源条目，已按优选口径排好序
 * @param recommendedKey 推荐源键（最快且章节最全）；无源时 null
 * @param selectedKey 当前选中源键；默认落推荐源，用户点选后随动
 * @param failedSources 本轮启用但未回源的书源清单；已被截断时末尾计数由展示层兜底
 */
data class SourceCompareSheetState(
    val bookKey: String,
    val title: String,
    val author: String,
    val entries: List<SourceCompareEntry>,
    val recommendedKey: String?,
    val selectedKey: String?,
    val failedSources: List<SourceFailureEntry> = emptyList(),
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
     * 按组键构造半屏状态；组内无副本且无已藏基线书卷时返回 null（调用方按无源兜底，不造空壳半屏）。
     *
     * 同源多副本归并口径：章节数取最大值、最新章节取首个非空、更新时间取最大值、
     * 完整度取最大值、命中副本数累加；测速耗时取测速榜该源本轮实测值。
     *
     * @param baseline 书架已藏的当前书卷；远程组未覆盖其当前源时，作为「当前源」基线条目兜底进半屏，
     * 保证半屏打开时至少能看到书卷现在挂在哪个源上，不留空挂。
     */
    fun build(
        books: List<SearchBook>,
        board: SourceSpeedboard,
        targetKey: String,
        baseline: Book? = null,
    ): SourceCompareSheetState? {
        val group = books.filter { bookKey(it.name, it.author) == targetKey }
        val remoteEntries = group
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
                    bookUrl = first.bookUrl,
                    current = baseline?.origin == origin,
                )
            }

        val entries = if (baseline != null && remoteEntries.none { it.sourceKey == baseline.origin }) {
            remoteEntries + baselineEntry(baseline, board.elapsedOf(baseline.origin))
        } else {
            remoteEntries
        }

        if (entries.isEmpty()) return null

        val ordered = SourcePicker.pickOrdered(entries)
        val recommended = ordered.firstOrNull()?.sourceKey
        val title = (group.firstOrNull()?.name ?: baseline?.name).orEmpty()
        val author = (group.firstOrNull()?.author ?: baseline?.author).orEmpty()
        return SourceCompareSheetState(
            bookKey = targetKey,
            title = title,
            author = author,
            entries = ordered,
            recommendedKey = recommended,
            selectedKey = recommended,
        )
    }

    /**
     * 已藏书卷 → 基线对比条目。书架条目不经过远程检索累积，其字段直接取本地 Book；
     * 耗时按测速榜回填（本轮恰好回源同源时），否则记未回源，不臆造耗时。
     */
    fun baselineEntry(book: Book, elapsedMs: Long?): SourceCompareEntry {
        val completeness = listOf(
            !book.latestChapterTitle.isNullOrBlank(),
            book.totalChapterNum > 0,
            !book.intro.isNullOrBlank(),
        ).count { it }
        return SourceCompareEntry(
            sourceKey = book.origin,
            sourceName = book.originName.ifBlank { book.origin },
            elapsedMs = elapsedMs,
            chapterCount = book.totalChapterNum,
            latestChapter = book.latestChapterTitle,
            updateTime = book.latestChapterTime,
            completeness = completeness,
            matchedCount = 1,
            arrived = elapsedMs != null,
            bookUrl = book.bookUrl,
            current = true,
        )
    }
}

/**
 * 逐源失败清单归集：本轮启用书源中「始终未回源」的源列为未响应。
 *
 * 边界口径（不碰 core 回调）：core 单源 30s 超时 / 源不可用的逐源异常文本不上抛到结果层；
 * 这里以「测速榜无该源首结果记录」作为未响应代理信号——回源过的源必有到达记录，
 * 未记录即本轮未给出任何书目。原因文案统一兜底，不编造具体超时秒数。
 */
object SourceFailureList {

    /** 未响应统一兜底文案。 */
    const val REASON_NO_RESPONSE: String = "未响应 / 超时"

    /** 清单最多展示条数；超出由展示层按剩余计数兜底，不把整页启用源全铺进半屏。 */
    const val MAX_SHOWN: Int = 12

    /**
     * 差集：启用源候选 − 已回源键 = 未响应清单。
     *
     * @param arrivedKeys 本轮测速榜已回源的源键集合
     * @param candidates 启用源候选（源键 → 显示名）；键空白的脏条目直接剔除
     */
    fun diff(
        arrivedKeys: Set<String>,
        candidates: List<Pair<String, String>>,
    ): List<SourceFailureEntry> {
        val missing = candidates.filter { it.first.isNotBlank() && it.first !in arrivedKeys }
        return missing.take(MAX_SHOWN).map { (key, name) ->
            SourceFailureEntry(
                sourceKey = key,
                sourceName = name.ifBlank { key },
                reason = REASON_NO_RESPONSE,
            )
        }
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
