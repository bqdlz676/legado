package io.legado.app.model.localBook

import io.legado.app.constant.AppLog
import io.legado.app.core.importer.ChapterSplitRules
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookChapter
import io.legado.app.exception.EmptyFileException
import io.legado.app.help.book.isLocalModified
import io.legado.app.utils.EncodingDetect
import io.legado.app.utils.MD5Utils
import io.legado.app.utils.StringUtils
import java.nio.charset.Charset

/**
 * 本地 TXT 分章引擎桥接件（core `ChapterSplitRules` 的书内接线件）。
 *
 * 分工（不另起一套标题识别 / 层级判定算法）：
 *  - 哪些行是章节标题、命中哪类编号规则（第N章 / 回 / 节 / 卷 / 番外 / 序 / 楔子 / 尾声 / 后记 /
 *    纯数字）、行区间、超短间距疑似误切、卷首内容区间，全部在 core [ChapterSplitRules] 纯内核内
 *    完成；本桥只把内核结论映射成既有 [BookChapter] 结构（章节名 / 起止偏移 / 卷层级 / 字数），
 *    并在引擎不可用时回落老正则分章路径。
 *  - 主备关系：引擎为主路径；内核落封闭失败态（空全文 / 未识别标题 / 超量拒绝）或抛异常、或切出
 *    零章节时，回落调用方注入的老正则兜底件，回落路线与原因写进 [ChapterSplitReport] 并落 AppLog
 *    trace，不留「走了哪条路」的空白态。
 *  - 偏移口径：内核给的是行区间；本桥按同一换行口径（`\r\n|\r|\n`）还原字符偏移，再按文件编码
 *    前缀编码折算成字节偏移，与老路径 `BookChapter.start/end` 同一把尺子，既有按偏移切片取正文的
 *    读取链路不改尺子。
 *  - 差异归因：引擎与老正则章数不一致时，报告带回标题规则命中分布、疑似误切章数、卷层级章数、卷首
 *    字数，以及两边标题差集（引擎多出 / 老正则多出），归因到标题行识别差与目录行剔除差，不做含糊
 *    结论。
 */
object EngineChapterBridge {

    /** 分章路线：引擎主路径 / 老正则兜底。 */
    enum class SplitRoute {
        /** 引擎 [ChapterSplitRules] 成功切出非空章节。 */
        ENGINE,

        /** 引擎不可用，回落老正则分章。 */
        REGEX_FALLBACK,
    }

    /**
     * 一次分章的回执：路线、两边章数、规则分布与可解释归因。
     *
     * @property route 实际走的路线。
     * @property engineChapterCount 引擎切出的章数；未跑引擎 / 引擎失败为 0。
     * @property fallbackChapterCount 老正则兜底件产出的章数；引擎成功未跑兜底为 0。
     * @property headingByRule 标题规则标签 → 命中标题行数（标题行识别差归因）。
     * @property suspectCount 引擎标记的疑似误切章数（短间距目录行 / 插话残留剔除差归因）。
     * @property volumeCount 卷层级章数（规则识别为卷 / 部骨架标题的章数）。
     * @property preambleChars 首个标题之前卷首正文字符数（前言 / 卷首处理归因）。
     * @property reason 路线原因 / 封闭态说明；引擎成功为成功留痕短句。
     * @property notes 内核多命中取高、疑似误切等留痕条目，可回源核对。
     * @property engineOnlyTitles 引擎切出、老正则未切出的标题（引擎识别多出）。
     * @property fallbackOnlyTitles 老正则切出、引擎未切出的标题（引擎漏识别）。
     * @property mergedCount 决策回注中并入相邻章而摘除的残章数（`MergeInto`）。
     * @property splitCount 决策回注中超长章复刻出的段数（`SplitAt`）。
     * @property unresolvedCount 决策回注中无法决断、保留整章挂待人工标记的条目数（`Unresolvable`）。
     */
    data class ChapterSplitReport(
        val route: SplitRoute,
        val engineChapterCount: Int,
        val fallbackChapterCount: Int,
        val headingByRule: Map<String, Int>,
        val suspectCount: Int,
        val volumeCount: Int,
        val preambleChars: Int,
        val reason: String,
        val notes: List<String>,
        val engineOnlyTitles: List<String>,
        val fallbackOnlyTitles: List<String>,
        val mergedCount: Int = 0,
        val splitCount: Int = 0,
        val unresolvedCount: Int = 0,
    ) {
        /** 两边章数是否不一致；不一致时以标题差集与规则分布归因。 */
        val diverged: Boolean get() = engineChapterCount != fallbackChapterCount
    }

    /** 最近一次分章回执；仅用于排障 / 核对，不参与正文读取链路。 */
    @Volatile
    var lastReport: ChapterSplitReport? = null
        private set

    /**
     * 对本地 TXT 书籍分章。
     *
     * @param book 本地书籍；编码探测沿用既有 `book.fileCharset()` / [EncodingDetect] 口径。
     * @param fallback 老正则兜底件（既有 `TextFile.getChapterList`），仅在引擎不可用时调用。
     * @return `(章节列表, 回执)`；兜底件也失败时列表为空，原因落在回执 [ChapterSplitReport.reason]。
     */
    fun split(book: Book, fallback: () -> ArrayList<BookChapter>): Pair<ArrayList<BookChapter>, ChapterSplitReport> {
        val text = runCatching { readBookText(book) }.getOrElse { e ->
            val fallbackList = runCatching(fallback).getOrElse { arrayListOf() }
            val report = ChapterSplitReport(
                route = SplitRoute.REGEX_FALLBACK,
                engineChapterCount = 0,
                fallbackChapterCount = fallbackList.size,
                headingByRule = emptyMap(),
                suspectCount = 0,
                volumeCount = 0,
                preambleChars = 0,
                reason = "引擎读取正文失败：${e.message ?: e.javaClass.simpleName}",
                notes = emptyList(),
                engineOnlyTitles = emptyList(),
                fallbackOnlyTitles = fallbackList.map { it.title },
            )
            publish(report)
            return fallbackList to report
        }

        val engineResult = runCatching { ChapterSplitRules.split(text) }.getOrElse { e ->
            val fallbackList = runCatching(fallback).getOrElse { arrayListOf() }
            val report = ChapterSplitReport(
                route = SplitRoute.REGEX_FALLBACK,
                engineChapterCount = 0,
                fallbackChapterCount = fallbackList.size,
                headingByRule = emptyMap(),
                suspectCount = 0,
                volumeCount = 0,
                preambleChars = 0,
                reason = "引擎分章异常：${e.message ?: e.javaClass.simpleName}",
                notes = emptyList(),
                engineOnlyTitles = emptyList(),
                fallbackOnlyTitles = fallbackList.map { it.title },
            )
            publish(report)
            return fallbackList to report
        }

        when (engineResult) {
            is ChapterSplitRules.SplitResult.Split -> {
                val mapped = mapSplit(book, text, engineResult)
                // 决策回注：残章并入 / 超长按段切分 / 无法决断留痕，真改到章表上；内核四态封闭。
                val charset = book.fileCharset()
                val applied = ChapterDecisionApplier.apply(mapped.entries, text, charset)
                val chapters = applied.first
                val decision = applied.second
                if (chapters.isEmpty()) {
                    val fallbackList = runCatching(fallback).getOrElse { arrayListOf() }
                    val report = ChapterSplitReport(
                        route = SplitRoute.REGEX_FALLBACK,
                        engineChapterCount = 0,
                        fallbackChapterCount = fallbackList.size,
                        headingByRule = ruleCounts(engineResult),
                        suspectCount = engineResult.chapters.count { it.suspect },
                        volumeCount = engineResult.chapters.count { it.rule == ChapterSplitRules.HeadingRule.VolumeNumber },
                        preambleChars = engineResult.preamble?.charCount ?: 0,
                        reason = "引擎未切出有效章节，回落老正则分章",
                        notes = engineResult.notes,
                        engineOnlyTitles = emptyList(),
                        fallbackOnlyTitles = fallbackList.map { it.title },
                    )
                    publish(report)
                    return fallbackList to report
                }

                val report = ChapterSplitReport(
                    route = SplitRoute.ENGINE,
                    engineChapterCount = chapters.size,
                    fallbackChapterCount = 0,
                    headingByRule = ruleCounts(engineResult),
                    suspectCount = engineResult.chapters.count { it.suspect },
                    volumeCount = chapters.count { it.isVolume },
                    preambleChars = engineResult.preamble?.charCount ?: 0,
                    reason = "引擎分章成功",
                    notes = engineResult.notes + decision.notes,
                    engineOnlyTitles = emptyList(),
                    fallbackOnlyTitles = emptyList(),
                    mergedCount = decision.merged,
                    splitCount = decision.split,
                    unresolvedCount = decision.unresolvedCount,
                )
                publish(report)
                return chapters to report
            }

            is ChapterSplitRules.SplitResult.EmptyText -> {
                val fallbackList = runCatching(fallback).getOrElse { arrayListOf() }
                val report = ChapterSplitReport(
                    route = SplitRoute.REGEX_FALLBACK,
                    engineChapterCount = 0,
                    fallbackChapterCount = fallbackList.size,
                    headingByRule = emptyMap(),
                    suspectCount = 0,
                    volumeCount = 0,
                    preambleChars = 0,
                    reason = "引擎判空全文（EmptyText），回落老正则分章",
                    notes = emptyList(),
                    engineOnlyTitles = emptyList(),
                    fallbackOnlyTitles = fallbackList.map { it.title },
                )
                publish(report)
                return fallbackList to report
            }

            is ChapterSplitRules.SplitResult.Unrecognized -> {
                val fallbackList = runCatching(fallback).getOrElse { arrayListOf() }
                val reason = buildString {
                    append(engineResult.reason)
                    if (engineResult.hints.isNotEmpty()) append("；提示：").append(engineResult.hints.joinToString("、"))
                }
                val report = ChapterSplitReport(
                    route = SplitRoute.REGEX_FALLBACK,
                    engineChapterCount = 0,
                    fallbackChapterCount = fallbackList.size,
                    headingByRule = emptyMap(),
                    suspectCount = 0,
                    volumeCount = 0,
                    preambleChars = 0,
                    reason = reason,
                    notes = emptyList(),
                    engineOnlyTitles = emptyList(),
                    fallbackOnlyTitles = fallbackList.map { it.title },
                )
                publish(report)
                return fallbackList to report
            }

            is ChapterSplitRules.SplitResult.OverflowRejected -> {
                val fallbackList = runCatching(fallback).getOrElse { arrayListOf() }
                val report = ChapterSplitReport(
                    route = SplitRoute.REGEX_FALLBACK,
                    engineChapterCount = 0,
                    fallbackChapterCount = fallbackList.size,
                    headingByRule = emptyMap(),
                    suspectCount = 0,
                    volumeCount = 0,
                    preambleChars = 0,
                    reason = engineResult.reason,
                    notes = emptyList(),
                    engineOnlyTitles = emptyList(),
                    fallbackOnlyTitles = fallbackList.map { it.title },
                )
                publish(report)
                return fallbackList to report
            }
        }
    }

    /** 读全书解码文本；编码探测口径与既有 `TextFile` 一致（空文件抛 [EmptyFileException]）。 */
    private fun readBookText(book: Book): String {
        LocalBook.getBookInputStream(book).use { bis ->
            val bytes = bis.readBytes()
            if (bytes.isEmpty()) throw EmptyFileException("Unexpected Empty Txt File")
            if (book.charset.isNullOrBlank() || book.isLocalModified()) {
                book.charset = EncodingDetect.getEncode(bytes)
            }
            return String(bytes, book.fileCharset())
        }
    }

    /** 引擎 Split 结论 → [BookChapter] 列表 + 决策回注条目；卷首内容先出「前言」章，其后按标题行序出章。 */
    private fun mapSplit(
        book: Book,
        text: String,
        split: ChapterSplitRules.SplitResult.Split,
    ): MappedChapters {
        val lines = LINE_SPLIT_REGEX.split(text)
        val lineStart = IntArray(lines.size + 1)
        var cursor = 0
        lines.forEachIndexed { index, line ->
            lineStart[index] = cursor
            cursor += line.length + 1 // 换行符计一个字符，与行区间口径一致
        }
        lineStart[lines.size] = text.length

        val chapters = arrayListOf<BookChapter>()
        val entries = mutableListOf<ChapterDecisionApplier.DecisionEntry>()

        /** 段落边界：章内各行首字符相对正文起点的偏移，升序去重；切点只落这些边界。 */
        fun paragraphOffsets(
            bodyStartChar: Int,
            bodyEndChar: Int,
            startLine: Int,
            endLine: Int,
        ): List<Int> {
            val bodyLength = bodyEndChar - bodyStartChar
            return (startLine..endLine).map { lineStart[it] - bodyStartChar }
                .filter { it in 1 until bodyLength }
                .distinct()
                .sorted()
        }

        fun register(
            chapter: BookChapter,
            bodyLength: Int,
            isVolume: Boolean,
            bodyStartChar: Int,
            bodyEndChar: Int,
            startLine: Int,
            endLine: Int,
        ) {
            entries += ChapterDecisionApplier.DecisionEntry(
                chapter = chapter,
                bodyLength = bodyLength,
                level = if (isVolume) 1 else 0,
                paragraphOffsets = paragraphOffsets(bodyStartChar, bodyEndChar, startLine, endLine),
                bodyStartChar = bodyStartChar,
                bodyEndChar = bodyEndChar,
            )
        }

        split.preamble?.let { preamble ->
            val bodyStart = lineStart[preamble.startLine].coerceAtMost(text.length)
            val bodyEnd = lineStart[(preamble.endLine + 1).coerceAtMost(lines.size)]
            if (bodyEnd > bodyStart) {
                val chapter = buildChapter(
                    book = book,
                    text = text,
                    title = "前言",
                    index = chapters.size,
                    bodyStartChar = bodyStart,
                    bodyEndChar = bodyEnd,
                    bodyChars = preamble.charCount,
                    isVolume = false,
                    suspect = false,
                )
                chapters += chapter
                register(chapter, preamble.charCount, false, bodyStart, bodyEnd,
                    preamble.startLine, preamble.endLine)
            }
        }

        split.chapters.forEachIndexed { index, chapter ->
            val bodyStart = lineStart[(chapter.startLine + 1).coerceAtMost(lines.size)]
                .coerceAtMost(lineStart[(chapter.endLine + 1).coerceAtMost(lines.size)])
            val bodyEnd = lineStart[(chapter.endLine + 1).coerceAtMost(lines.size)]
            val isVolume = chapter.rule == ChapterSplitRules.HeadingRule.VolumeNumber
            val mapped = buildChapter(
                book = book,
                text = text,
                title = chapter.title,
                index = chapters.size,
                bodyStartChar = bodyStart,
                bodyEndChar = bodyEnd,
                bodyChars = chapter.bodyCharCount,
                isVolume = isVolume,
                suspect = chapter.suspect,
            )
            chapters += mapped
            register(mapped, chapter.bodyCharCount, isVolume, bodyStart, bodyEnd,
                chapter.startLine, chapter.endLine)
        }
        return MappedChapters(chapters, entries)
    }

    /** 映射结果：章表 + 喂给决策内核的正文统计条目（一一对应，顺序即目录顺序）。 */
    private data class MappedChapters(
        val chapters: ArrayList<BookChapter>,
        val entries: List<ChapterDecisionApplier.DecisionEntry>,
    )

    /** 拼单章：偏移按编码前缀折算字节，url 口径与老路径一致（书名 + 序号 + 标题取 MD516）。 */
    private fun buildChapter(
        book: Book,
        text: String,
        title: String,
        index: Int,
        bodyStartChar: Int,
        bodyEndChar: Int,
        bodyChars: Int,
        isVolume: Boolean,
        suspect: Boolean,
    ): BookChapter {
        val charset = book.fileCharset()
        val chapter = BookChapter()
        chapter.title = title
        chapter.index = index
        chapter.bookUrl = book.bookUrl
        chapter.url = MD5Utils.md5Encode16(book.originName + index + title)
        chapter.start = charOffsetToBytes(text, bodyStartChar, charset)
        chapter.end = charOffsetToBytes(text, bodyEndChar, charset)
        chapter.isVolume = isVolume
        chapter.wordCount = StringUtils.wordCountFormat(bodyChars)
        if (suspect) {
            // 疑似误切留痕：不删章、不并章，标记交目录核对；tag 既有附加信息位，不复用业务字段。
            chapter.tag = "引擎疑似误切"
        }
        return chapter
    }

    /** 字符偏移 → 字节偏移：前缀按目标编码重新编码取长度，保证边界落在字符 / 字节边界上。 */
    private fun charOffsetToBytes(text: String, offset: Int, charset: Charset): Long {
        val clamped = offset.coerceIn(0, text.length)
        return text.substring(0, clamped).toByteArray(charset).size.toLong()
    }

    /** 标题规则分布：规则标签 → 命中行数，供标题行识别差归因。 */
    private fun ruleCounts(split: ChapterSplitRules.SplitResult.Split): Map<String, Int> {
        return split.chapters.groupingBy { it.rule.label }
            .eachCount()
    }

    /** 发布回执并写 trace：路线、章数、规则分布、疑似 / 卷层级 / 卷首与标题差集一次落 AppLog。 */
    private fun publish(report: ChapterSplitReport) {
        lastReport = report
        val routeLabel = if (report.route == SplitRoute.ENGINE) "引擎分章" else "回落老正则"
        val message = buildString {
            append("[X42 分章] ").append(routeLabel)
            append("；引擎章数=").append(report.engineChapterCount)
            append("，老正则章数=").append(report.fallbackChapterCount)
            if (report.headingByRule.isNotEmpty()) {
                append("；标题规则=")
                append(report.headingByRule.entries.joinToString { "${it.key}:${it.value}" })
            }
            if (report.suspectCount > 0) append("；疑似误切=").append(report.suspectCount)
            if (report.volumeCount > 0) append("；卷层级=").append(report.volumeCount)
            if (report.preambleChars > 0) append("；卷首字数=").append(report.preambleChars)
            if (report.mergedCount > 0) append("；并入残章=").append(report.mergedCount)
            if (report.splitCount > 0) append("；超长切段=").append(report.splitCount)
            if (report.unresolvedCount > 0) append("；待人工分段=").append(report.unresolvedCount)
            if (report.reason.isNotBlank()) append("；原因=").append(report.reason)
            if (report.engineOnlyTitles.isNotEmpty()) {
                append("；引擎多出标题=").append(report.engineOnlyTitles.joinToString())
            }
            if (report.fallbackOnlyTitles.isNotEmpty()) {
                append("；老正则多出标题=").append(report.fallbackOnlyTitles.joinToString())
            }
        }
        AppLog.put(message)
    }

    /** 行分隔口径与内核 `ChapterSplitRules.LINE_SPLIT_REGEX` 保持一致（CRLF / LF / CR）。 */
    private val LINE_SPLIT_REGEX = Regex("\r\n|\r|\n")
}
