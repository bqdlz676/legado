package io.legado.app.core.host.bookdetail.compose

import io.legado.app.core.host.bookdetail.model.BookBrief
import io.legado.app.core.host.bookdetail.model.BookFlags
import io.legado.app.core.host.bookdetail.model.BookMeta

/**
 * 详情页组装用进度快照（本包自声明，不引用 readprogress 宿主包）。
 *
 * @property chapterIndex 当前读到章下标；null 表示无进度，<0 按下标缺失口径处理。
 * @property chapterCount 总章数；null 表示缺失。
 * @property percent 总进度，恒应 ∈ [0,1]；null 表示缺失，越界按缺失兜底。
 */
data class DetailProgress(
    val chapterIndex: Int?,
    val chapterCount: Int?,
    val percent: Float?,
)

/**
 * 把 Brief / Meta / Flags / 进度拼成有序段列表。
 *
 * 为什么这样做：数据层只存 null 缺失，组装层统一出「未知」占位行——缺字段出占位而
 * 不空行，段结构稳定；本件纯 JVM 纯推导，不读系统钟，时区由构造注入。
 * 适用条件：core 调度层；不碰 IO / 文件 / 协程 / 日志 / 随机。
 */
class DetailAssembler(
    /** 本地时区相对 UTC 的偏移秒数（东八区 = 28800）；core 侧不引日期库，日期自算。 */
    private val zoneOffsetSeconds: Int = 0,
) {

    companion object {
        /** 缺失字段统一占位串。 */
        const val UNKNOWN = "未知"
    }

    /**
     * 组装三段：简介、书籍信息、阅读进度；先后由 [order] 决定。
     *
     * @param brief 概要快照。
     * @param meta 元信息快照。
     * @param flags 书架与缓存标记。
     * @param progress 进度快照，可空（整段进度出占位行，不丢段）。
     * @param order 段顺序策略。
     */
    fun assemble(
        brief: BookBrief,
        meta: BookMeta,
        flags: BookFlags,
        progress: DetailProgress?,
        order: DetailOrder = DetailOrder.INTRO_BEFORE_PROGRESS,
    ): List<DetailSection> {
        val sections = listOf(
            introSection(meta),
            infoSection(brief, meta),
            progressSection(flags, progress),
        )
        return order.place(sections)
    }

    /** 简介段：单行回显原文；缺失出占位行。 */
    private fun introSection(meta: BookMeta): DetailSection {
        val value = if (meta.intro.isNullOrBlank()) UNKNOWN else meta.intro.trim()
        return DetailSection(DetailSection.TITLE_INTRO, listOf(DetailRow("简介", value)))
    }

    /** 书籍信息段：六行恒在，缺一行补一行占位。 */
    private fun infoSection(brief: BookBrief, meta: BookMeta): DetailSection {
        val rows = listOf(
            DetailRow("作者", blankOr(brief.author)),
            DetailRow("来源", blankOr(meta.source)),
            DetailRow("分类", blankOr(meta.category)),
            DetailRow("字数", formatWordCount(brief.wordCount)),
            DetailRow("章数", formatChapterCount(brief.chapterCount)),
            DetailRow("更新时间", formatUpdatedAt(meta.updatedAtMs)),
        )
        return DetailSection(DetailSection.TITLE_INFO, rows)
    }

    /** 阅读进度段：进度 / 当前章节 / 阅读状态三行恒在。 */
    private fun progressSection(flags: BookFlags, progress: DetailProgress?): DetailSection {
        val rows = listOf(
            DetailRow("进度", formatPercent(progress?.percent)),
            DetailRow("当前章节", formatChapter(progress?.chapterIndex, progress?.chapterCount)),
            DetailRow("阅读状态", formatStatus(flags, progress)),
        )
        return DetailSection(DetailSection.TITLE_PROGRESS, rows)
    }

    private fun blankOr(raw: String?): String =
        if (raw.isNullOrBlank()) UNKNOWN else raw.trim()

    private fun formatWordCount(wordCount: Long?): String {
        if (wordCount == null || wordCount <= 0) return UNKNOWN
        return "$wordCount 字"
    }

    private fun formatChapterCount(chapterCount: Int?): String {
        if (chapterCount == null || chapterCount <= 0) return UNKNOWN
        return "$chapterCount 章"
    }

    /**
     * 毫秒 → 「YYYY年M月D日」。
     * 为什么自算而不引日期库：core 层要可复现、不依赖时区数据库；只做整日界偏移与公历反解，够用且可复现。
     * 偏移非法（超 ±18:00）钳 0，与 DayFromMs 同口径，不抛异常。
     */
    private fun formatUpdatedAt(updatedAtMs: Long?): String {
        if (updatedAtMs == null || updatedAtMs < 0) return UNKNOWN
        val offset = if (zoneOffsetSeconds in -64800..64800) zoneOffsetSeconds else 0
        val epochDay = Math.floorDiv(updatedAtMs + offset.toLong() * 1000L, 86_400_000L)
        val (year, month, day) = civilFromEpochDay(epochDay)
        return "${year}年${month}月${day}日"
    }

    /** 日序数 → 公历年月日（Howard Hinnant 的 civil_from_days，纯整数运算）。 */
    private fun civilFromEpochDay(epochDay: Long): Triple<Int, Int, Int> {
        val z = epochDay + 719468L
        val era = (if (z >= 0) z else z - 146096L) / 146097L
        val doe = z - era * 146097L
        val yoe = (doe - doe / 1460L + doe / 36524L - doe / 146096L) / 365L
        val y0 = yoe + era * 400L
        val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
        val mp = (5L * doy + 2L) / 153L
        val d = doy - (153L * mp + 2L) / 5L + 1L
        val m = if (mp < 10L) mp + 3L else mp - 9L
        val y = if (m <= 2L) y0 + 1L else y0
        return Triple(y.toInt(), m.toInt(), d.toInt())
    }

    private fun formatPercent(percent: Float?): String {
        if (percent == null || percent < 0f || percent > 1f) return UNKNOWN
        val whole = Math.round(percent * 100f)
        return "$whole%"
    }

    private fun formatChapter(chapterIndex: Int?, chapterCount: Int?): String {
        if (chapterIndex == null || chapterIndex < 0) return UNKNOWN
        val head = "第 ${chapterIndex + 1} 章"
        return if (chapterCount != null && chapterCount > 0) "$head / 共 $chapterCount 章" else head
    }

    private fun formatStatus(flags: BookFlags, progress: DetailProgress?): String {
        if (flags.finished) return "已读完"
        val hasProgress = progress != null &&
            ((progress.percent != null && progress.percent > 0f) ||
                (progress.chapterIndex != null && progress.chapterIndex > 0))
        return if (hasProgress) "在读" else "未开始"
    }
}
