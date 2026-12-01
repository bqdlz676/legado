package io.legado.app.core.annotate

/**
 * 批注摘录导出与整理内核：把多本书的批注 / 摘录按三种组织方式排成可导出的纯数据 + Markdown 片段。
 *
 * 〔与 W63 锚点、W74 线程的分工〕
 * - [AnnotationAnchor]（W63）管「批注锚点重锚」：正文修订后靠片段与前后文指纹把批注钉回新区间；
 *   本件不做片段匹配、不碰字符区间，只消费已经钉稳的批注纯数据。
 * - [AnnotationThread]（W74）管「回复线程结构」：谁挂谁之下、谁先谁后、哪些连发折叠；
 *   本件只取线程产物里的回复正文列表做缩进渲染，不重建父子树、不判孤儿 / 成环。
 * - 本件职责边界：导出组织（按书章 / 按时间 / 按标签）、同段去重计数、文本与 Markdown 渲染、
 *   超上限分片；持久化落盘、分享面板、剪贴板写入、文件格式选择归接线层。本件不联网、不写文件系统，
 *   全部产出为内存中的字符串与不可变结构体，纯 JVM 可测。
 *
 * 〔口径冻结〕
 * - 章节序号 0 起始，与 [AnnotationAnchor.AnnotationRecord.chapterIndex] 同口径；章锚人话渲染
 *   为「书名 · 第三章」，有章标题时优先用章标题。
 * - 同段去重键 = 书名 + 章节序号 + 原文片段；重复标注合并为一条并累加次数，批注正文 / 回复不丢。
 * - 标签全空的条目归入兜底标签 [UNTAGGED_LABEL]，不静默丢弃；兜底条数记入文档结构。
 * - 单条摘录超过 [MAX_EXCERPT_CHARS] 落 [ExportOutcome.Truncated]，不静默截断原文；
 *   整篇条目数超过 [ENTRIES_PER_CHUNK] 时按段落级分片，分片序号 1 起始。
 * - 批注为空、组织方式未知、书名为空、时间戳为负均为显式封闭分支，禁 null 兜底、禁默认值降级。
 */
object AnnotationExport {

    /** 单条摘录长度上限（字）：超过即落 Truncated，不在内核里静默裁字。 */
    const val MAX_EXCERPT_CHARS: Int = 120

    /** 每个分片容纳的条目数；超过按段落级分片，避免单次导出文本过长。 */
    const val ENTRIES_PER_CHUNK: Int = 20

    /** 标签全空时的兜底标签名；兜底不等于丢弃，条目仍入导出文档。 */
    const val UNTAGGED_LABEL: String = "未分类"

    /** 超限摘录在原因里预览的字数；超出部分以省略号留痕，不把整段脏文本灌进原因串。 */
    private const val EXCERPT_PREVIEW_CHARS: Int = 12

    /** 摘录 / 批注在 Markdown 里的一级引用前缀。 */
    private const val EXCERPT_QUOTE_PREFIX: String = "> "

    /** 回复在 Markdown 里的二级引用前缀，比摘录深一层以体现回复从属关系。 */
    private const val REPLY_QUOTE_PREFIX: String = ">> "

    /**
     * 导出组织方式：按书 + 章序 / 按时间倒序 / 按标签聚合。
     */
    enum class ExportMode {
        /** 先按书名、再按章节序号、最后按时间升序。 */
        ByBookChapter,

        /** 全部条目按时间戳倒序，同时间按摘录原文升序兜底定序。 */
        ByTimeDesc,

        /** 按标签分组聚合，组内时间倒序；兜底标签排在最后。 */
        ByTag,
    }

    /**
     * 待导出批注条目（不可变纯数据；失效分支也保留原值，供上层回显）。
     *
     * @param bookTitle 书名；空白为脏数据，由入口判拒
     * @param chapterIndex 章节序号（0 起始）
     * @param chapterTitle 章标题；空串时按序号渲染「第 N 章」
     * @param excerpt 原文摘录；身份去重键的一部分
     * @param note 批注正文；空串表示仅划线无批注
     * @param replies 回复正文列表；顺序由 W74 线程层给定，本件不重排父子
     * @param tags 标签列表；全空时归兜底标签
     * @param timestamp 批注时刻（毫秒时间戳，非负）
     * @param occurrenceCount 同段标注次数；去重合并时累加，单条为 1
     */
    data class ExportAnnotation(
        val bookTitle: String,
        val chapterIndex: Int,
        val chapterTitle: String,
        val excerpt: String,
        val note: String,
        val replies: List<String>,
        val tags: List<String>,
        val timestamp: Long,
        val occurrenceCount: Int = 1,
    )

    /**
     * 分片：一篇导出文档按段落级切出的一段；序号 1 起始，[total] 为分片总数。
     *
     * @param index 本分片序号（1 起始）
     * @param total 分片总数
     * @param entryCount 本分片条目数
     * @param markdown 本分片 Markdown 片段（含分片头）
     */
    data class ExportChunk(
        val index: Int,
        val total: Int,
        val entryCount: Int,
        val markdown: String,
    )

    /**
     * 去重合并段：同段重复标注合并后的结构体；次数累加，批注正文与回复原样保留不丢。
     *
     * @param occurrenceCount 合并进来的重复标注条数
     * @param firstTimestamp 组内最早批注时刻
     * @param lastTimestamp 组内最晚批注时刻
     * @param notes 组内全部非空批注正文，按时间顺序保留
     */
    data class MergedEntry(
        val bookTitle: String,
        val chapterIndex: Int,
        val excerpt: String,
        val occurrenceCount: Int,
        val firstTimestamp: Long,
        val lastTimestamp: Long,
        val notes: List<String>,
    )

    /**
     * 导出文档：结构体条目 + 整篇 Markdown 片段；不落盘，由接线层决定去向。
     *
     * @param untaggedCount 走兜底标签 [UNTAGGED_LABEL] 的条目数；0 表示无标签缺失
     */
    data class ExportDoc(
        val mode: ExportMode,
        val entries: List<ExportAnnotation>,
        val markdown: String,
        val untaggedCount: Int,
    )

    /**
     * 导出封闭结果：已成片导出 / 已去重合并 / 摘录超限截断 / 数据不足 四态互斥，禁 null。
     */
    sealed interface ExportOutcome {

        /** 校验通过、未发生去重合并；[chunks] 为段落级分片，整篇文本见 [ExportDoc.markdown]。 */
        data class Exported(
            val doc: ExportDoc,
            val chunks: List<ExportChunk>,
        ) : ExportOutcome

        /** 存在同段重复标注，已合并累加次数；[merged] 为被合并的重复段清单。 */
        data class Deduplicated(
            val doc: ExportDoc,
            val merged: List<MergedEntry>,
            val reason: String,
        ) : ExportOutcome

        /** 有条目摘录超过 [MAX_EXCERPT_CHARS]；[doc] 仅含未超限条目，超限原值在 [reason] 留痕。 */
        data class Truncated(
            val doc: ExportDoc,
            val reason: String,
        ) : ExportOutcome

        /** 数据不足：批注为空 / 组织方式未知 / 书名为空 / 时间戳为负；待补齐后可重试。 */
        data class InsufficientData(
            val reason: String,
        ) : ExportOutcome
    }

    /**
     * 组织方式字符串键 → 枚举；未知键返回 null，交入口落 [ExportOutcome.InsufficientData]。
     *
     * 为什么留字符串入口：上层（UI / 持久化配置）通常存的是口径键名，枚举映射集中在此，
     * 避免把「未知键」散落到调用方各自判空。
     */
    fun modeForKey(key: String?): ExportMode? = when (key?.trim()) {
        "book", "chapter", "按书章" -> ExportMode.ByBookChapter
        "time", "时间", "按时间" -> ExportMode.ByTimeDesc
        "tag", "标签", "按标签" -> ExportMode.ByTag
        else -> null
    }

    /**
     * 导出入口：校验口径 → 标签兜底归一 → 摘录上限校验 → 同段去重 → 按方式排序 → 渲染 Markdown 分片。
     *
     * 纯函数：不读时钟、不联网、不写文件系统、不就地改动入参列表；全部结果为内存结构体与字符串。
     *
     * @param annotations 批注条目原始列表（顺序任意，入口内重排）
     * @param mode 组织方式；null 表示组织方式未知，落 [ExportOutcome.InsufficientData]
     */
    fun export(annotations: List<ExportAnnotation>, mode: ExportMode?): ExportOutcome {
        if (mode == null) {
            return ExportOutcome.InsufficientData("组织方式未知：未给出可识别的导出口径")
        }
        if (annotations.isEmpty()) {
            return ExportOutcome.InsufficientData("批注数为 0，无摘录可导出")
        }
        annotations.firstOrNull { it.bookTitle.isBlank() }?.let {
            return ExportOutcome.InsufficientData("有条目书名为空，书目身份缺失")
        }
        annotations.firstOrNull { it.timestamp < 0 }?.let {
            return ExportOutcome.InsufficientData(
                "条目「${it.excerpt}」时间戳为负（${it.timestamp}），时间口径非法",
            )
        }

        val overLimit = annotations.filter { it.excerpt.length > MAX_EXCERPT_CHARS }
        if (overLimit.isNotEmpty()) {
            val valid = annotations.filter { it.excerpt.length <= MAX_EXCERPT_CHARS }
            val validNormalized = valid.map { normalizeTags(it) }
            val doc = buildDoc(
                entries = validNormalized.map { it.first },
                mode = mode,
                untaggedCount = validNormalized.count { it.second },
            )
            val sample = overLimit.first().excerpt.take(EXCERPT_PREVIEW_CHARS)
            return ExportOutcome.Truncated(
                doc = doc,
                reason = "${overLimit.size} 条摘录超过 $MAX_EXCERPT_CHARS 字上限" +
                    "（示例：「${sample}…」共 ${overLimit.first().excerpt.length} 字），未静默截断原文",
            )
        }

        val normalized = annotations.map { normalizeTags(it) }
        val untaggedCount = normalized.count { it.second }
        val entries = normalized.map { it.first }
        val (deduped, merged) = deduplicate(entries)
        val ordered = order(deduped, mode)
        val doc = buildDoc(ordered, mode, untaggedCount)

        return if (merged.isNotEmpty()) {
            ExportOutcome.Deduplicated(
                doc = doc,
                merged = merged,
                reason = "同段重复标注 ${merged.size} 组，已合并并累加次数",
            )
        } else {
            ExportOutcome.Exported(doc = doc, chunks = chunkDoc(doc))
        }
    }

    /** 标签兜底：剔空白标签；全空时挂 [UNTAGGED_LABEL]，返回（归一后条目, 是否走兜底）。 */
    private fun normalizeTags(entry: ExportAnnotation): Pair<ExportAnnotation, Boolean> {
        val clean = entry.tags.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isNotEmpty()) return entry.copy(tags = clean) to false
        return entry.copy(tags = listOf(UNTAGGED_LABEL)) to true
    }

    /**
     * 同段去重：键 = 书名 + 章节序号 + 摘录原文；重复组合并次数，时间取首末，批注 / 回复并集保留。
     * 组内按时间排序后再合并，保证首末时间与批注次序确定。
     */
    private fun deduplicate(
        entries: List<ExportAnnotation>,
    ): Pair<List<ExportAnnotation>, List<MergedEntry>> {
        val groups = entries.groupBy { Triple(it.bookTitle, it.chapterIndex, it.excerpt) }
        val out = mutableListOf<ExportAnnotation>()
        val merged = mutableListOf<MergedEntry>()
        for ((_, group) in groups) {
            if (group.size == 1) {
                out += group.first()
                continue
            }
            val sorted = group.sortedBy { it.timestamp }
            val first = sorted.first()
            val notes = sorted.mapNotNull { it.note.ifBlank { null } }
            val replies = sorted.flatMap { it.replies }
            out += first.copy(
                note = notes.joinToString("；"),
                replies = replies,
                occurrenceCount = group.size,
            )
            merged += MergedEntry(
                bookTitle = first.bookTitle,
                chapterIndex = first.chapterIndex,
                excerpt = first.excerpt,
                occurrenceCount = group.size,
                firstTimestamp = sorted.first().timestamp,
                lastTimestamp = sorted.last().timestamp,
                notes = notes,
            )
        }
        return out to merged
    }

    /** 按组织方式排序；各方式均带兜底次序键，保证同键条目结果确定。 */
    private fun order(entries: List<ExportAnnotation>, mode: ExportMode): List<ExportAnnotation> = when (mode) {
        ExportMode.ByBookChapter -> entries.sortedWith(
            compareBy({ it.bookTitle }, { it.chapterIndex }, { it.timestamp }, { it.excerpt }),
        )
        ExportMode.ByTimeDesc -> entries.sortedWith(
            compareByDescending<ExportAnnotation> { it.timestamp }.thenBy { it.excerpt },
        )
        ExportMode.ByTag -> orderByTag(entries)
    }

    /** 标签聚合：兜底标签排最后；组内时间倒序，同时间按摘录原文升序。 */
    private fun orderByTag(entries: List<ExportAnnotation>): List<ExportAnnotation> {
        val tagOrder = entries.flatMap { it.tags }.distinct()
            .sortedWith(compareBy({ it == UNTAGGED_LABEL }, { it }))
        val byTag = entries.groupBy { it.tags.firstOrNull() ?: UNTAGGED_LABEL }
        val out = mutableListOf<ExportAnnotation>()
        for (tag in tagOrder) {
            out += byTag[tag].orEmpty().sortedWith(
                compareByDescending<ExportAnnotation> { it.timestamp }.thenBy { it.excerpt },
            )
        }
        return out
    }

    /** 组装文档结构体；整篇 Markdown 由条目块渲染而成，条目顺序以 [entries] 为准。 */
    private fun buildDoc(entries: List<ExportAnnotation>, mode: ExportMode, untaggedCount: Int): ExportDoc =
        ExportDoc(
            mode = mode,
            entries = entries,
            markdown = renderEntries(entries, mode),
            untaggedCount = untaggedCount,
        )

    /** 段落级分片：每片 [ENTRIES_PER_CHUNK] 条；片内 Markdown 重渲染并带「分片 i/n」头。 */
    private fun chunkDoc(doc: ExportDoc): List<ExportChunk> {
        if (doc.entries.size <= ENTRIES_PER_CHUNK) {
            return listOf(
                ExportChunk(
                    index = 1,
                    total = 1,
                    entryCount = doc.entries.size,
                    markdown = doc.markdown,
                ),
            )
        }
        val chunks = doc.entries.chunked(ENTRIES_PER_CHUNK)
        return chunks.mapIndexed { i, part ->
            val body = renderEntries(part, doc.mode)
            ExportChunk(
                index = i + 1,
                total = chunks.size,
                entryCount = part.size,
                markdown = "分片 ${i + 1}/${chunks.size}\n\n$body",
            )
        }
    }

    /** 渲染整篇：按标签聚合时先出标签小节头，其余方式条目块直接拼接。 */
    private fun renderEntries(entries: List<ExportAnnotation>, mode: ExportMode): String {
        if (mode != ExportMode.ByTag) {
            return entries.joinToString("\n\n") { renderEntry(it) }
        }
        val tags = entries.flatMap { it.tags }.distinct()
            .sortedWith(compareBy({ it == UNTAGGED_LABEL }, { it }))
        return tags.joinToString("\n\n") { tag ->
            val part = entries.filter { it.tags.firstOrNull() == tag }
            "## #" + escapeMarkdown(tag) + "\n\n" + part.joinToString("\n\n") { renderEntry(it) }
        }
    }

    /** 单条目块：章锚头 → 摘录引用 → 批注 / 次数 → 回复缩进 → 标签行；空字段不出行。 */
    private fun renderEntry(entry: ExportAnnotation): String {
        val lines = mutableListOf<String>()
        lines += "### " + renderAnchor(entry)
        lines += EXCERPT_QUOTE_PREFIX + "原文：" + escapeMarkdown(entry.excerpt.replace('\n', ' '))
        if (entry.note.isNotBlank()) {
            lines += "- 批注：" + escapeMarkdown(entry.note.replace('\n', ' '))
        }
        if (entry.occurrenceCount > 1) {
            lines += "- 标注 ${entry.occurrenceCount} 次"
        }
        entry.replies.forEach { reply ->
            lines += REPLY_QUOTE_PREFIX + "回复：" + escapeMarkdown(reply.replace('\n', ' '))
        }
        if (entry.tags.isNotEmpty()) {
            lines += "- 标签：" + entry.tags.joinToString(" #") { "#" + escapeMarkdown(it) }
        }
        return lines.joinToString("\n")
    }

    /**
     * 章锚人话：「**书名** · 第三章」；有章标题时标题优先，无标题按序号兜底。
     * 书名整体加粗，章名不随书名加粗，避免整行被 Markdown 当成一个粗体段。
     */
    internal fun renderAnchor(entry: ExportAnnotation): String {
        val book = "**" + escapeMarkdown(entry.bookTitle) + "**"
        val chapter = renderChapterLabel(entry.chapterIndex, entry.chapterTitle)
        return "$book · $chapter"
    }

    /** 章标题人话渲染：标题非空用标题；空标题把 0 起始序号翻成「第 N 章」中文序号。 */
    internal fun renderChapterLabel(chapterIndex: Int, chapterTitle: String): String {
        if (chapterTitle.isNotBlank()) return escapeMarkdown(chapterTitle)
        val ordinal = chapterIndex + 1
        return "第" + chineseNumeral(ordinal) + "章"
    }

    /** 小序号转中文数字：1→一 … 99→九十九；超出范围退回阿拉伯数字，不硬凑生造读法。 */
    private fun chineseNumeral(n: Int): String {
        if (n <= 0) return n.toString()
        val digits = "零一二三四五六七八九"
        if (n < 10) return digits[n].toString()
        if (n < 20) return "十" + if (n % 10 == 0) "" else digits[n % 10]
        val tens = n / 10
        val ones = n % 10
        if (tens > 9) return n.toString()
        return digits[tens] + "十" + if (ones == 0) "" else digits[ones]
    }

    /**
     * Markdown 转义：反斜杠先转，再转义会被解析为格式符的字符；换行在入口已替换为空格。
     * 为什么逐字符转：摘录 / 批注来自读者原文，可能含 `* _ [ ] \` 等排版符号，不转义会被
     * Markdown 解析成加粗 / 链接 / 代码段，破坏导出片段结构。
     */
    private fun escapeMarkdown(raw: String): String {
        var out = raw.replace("\\", "\\\\")
        for (ch in listOf('*', '_', '[', ']', '`', '#')) {
            out = out.replace(ch.toString(), "\\" + ch)
        }
        return out
    }
}
