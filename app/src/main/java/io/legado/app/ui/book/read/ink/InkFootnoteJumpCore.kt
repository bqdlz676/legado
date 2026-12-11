package io.legado.app.ui.book.read.ink

/**
 * 脚注跳转纯 JVM 件（对账 L-2、E-1、E-7；§4.2「图片 / 链接 / 脚注 / 朗读」行）。
 *
 * 断点回源（2026-12-10，`origin/bc-1210`，摸底证据）：
 *  - [InkFootnoteAnchor.extract] 只产条目、**不给任何位置**，因此无法跨页定位；
 *  - `InkReadController.registerFootnotes`（`InkReadController.kt:507`）在 main 内 **0 调用方**
 *    → 登记表恒空；
 *  - `InkLinkRouter` 的 `FootnoteRef` 分支（`InkLinkRouter.kt:49-52`）在 main 内 **0 消费方**
 *    → 点锚点无链路；
 *  - `InkFootnotePanel` 唯一宿主是阅读设置半屏（`D20ReaderOptionsSheet.kt:80`）→ 从正文点开的
 *    面板在正文页没有可视宿主。
 *
 * 本件只做**位置计算**：正文上标跨度、注文起始位、点中判定、目标页裁决、目标页自证。
 * 抽取规则与 [InkFootnoteAnchor] **同一组正则（逐字复制）**，条目的正文与去重仍走
 * [InkFootnoteAnchor] + [InkFootnoteCore.register]，不另立第二套抽取口径；
 * 本件不引用 View / Context / ReadBook，普通 JVM 单测可构造。
 *
 * 位置口径：入参 `chapterText` 取 `TextChapter.getContent()`（各页 `text` 顺次拼接），
 * 因此字符下标与「按页字数累计」一一对应，目标页可由字数累计精确反解
 * （见 [pageIndexByOffset]），不依赖排版层的 `chapterPosition` 近似。
 */
object InkFootnoteJumpCore {

    /** 脚注正文段标号：与 [InkFootnoteAnchor] 同源，唯一定义在 [InkFootnoteSpanProbe]。 */
    private val noteLineRegex = InkFootnoteSpanProbe.noteLineRegex

    /** 正文上标引用标号：与 [InkFootnoteAnchor] 同源，唯一定义在 [InkFootnoteSpanProbe]。 */
    private val refRegex = InkFootnoteSpanProbe.refRegex

    /** 空白归一，供页文本自证比对。 */
    private val spaceRegex = Regex("""\s+""")

    /**
     * 建章内脚注索引：上标跨度（文档序）+ 注文起始位 + 条目。
     *
     * @param chapterText 章正文（`TextChapter.getContent()`，各页 text 顺次拼接）。
     * @return 空正文 / 无注文段 / 无上标引用 → 各字段为空，不出悬空脚注。
     */
    fun index(chapterText: String): FootnoteChapterIndex {
        if (chapterText.isBlank()) {
            return FootnoteChapterIndex(emptyList(), emptyMap(), emptyList())
        }

        // 注文段：行首标号后的正文起始位（同一标号取首次出现，与 register 的「后覆盖」不冲突：
        // 位置只用于第一次跳页，取先出现者更贴近读者视线顺序）。
        val bodyStartById = LinkedHashMap<String, Int>()
        var lineStart = 0
        chapterText.split('\n').forEach { line ->
            val match = noteLineRegex.find(line)
            if (match != null) {
                val id = InkFootnoteSpanProbe.matchedId(match) ?: return@forEach
                val tailStart = match.range.last + 1
                if (tailStart <= line.length) {
                    val tail = line.substring(tailStart)
                    if (tail.isNotBlank()) {
                        val leading = tail.length - tail.trimStart().length
                        if (!bodyStartById.containsKey(id)) {
                            bodyStartById[id] = lineStart + tailStart + leading
                        }
                    }
                }
            }
            lineStart += line.length + 1
        }
        if (bodyStartById.isEmpty()) {
            return FootnoteChapterIndex(emptyList(), emptyMap(), emptyList())
        }

        // 上标引用：只收「有注文段」的标号，跨度按文档序。
        val spans = ArrayList<FootnoteRefSpan>()
        refRegex.findAll(InkFootnoteSpanProbe.maskEmphasis(chapterText)).forEach { match ->
            val id = InkFootnoteSpanProbe.matchedId(match) ?: return@forEach
            if (bodyStartById.containsKey(id)) {
                spans.add(FootnoteRefSpan(id = id, start = match.range.first, end = match.range.last))
            }
        }
        if (spans.isEmpty()) {
            return FootnoteChapterIndex(emptyList(), bodyStartById, emptyList())
        }

        return FootnoteChapterIndex(
            refSpans = spans,
            bodyStartById = bodyStartById,
            entries = InkFootnoteAnchor.extract(chapterText),
        )
    }

    /** 点中判定：命中上标跨度返回该跨度，否则 null（正文普通字不吞点击）。 */
    fun refAt(index: FootnoteChapterIndex, offset: Int): FootnoteRefSpan? =
        index.refSpans.firstOrNull { it.contains(offset) }

    /** 按 id 取条目；未登记返回 null（不造空条目、不弹空气泡）。 */
    fun entryOf(index: FootnoteChapterIndex, id: String): FootnoteEntry? =
        index.entries.firstOrNull { it.id == id }

    /**
     * 按页字数累计反解字符下标所在页（0 基）。
     *
     * 与 `TextChapter.getContent()` 的拼接顺序一致；越界向后夹到末页、向前夹到首页；
     * 空页表 → -1（调用侧据此「只开面板不跳页」）。
     */
    fun pageIndexByOffset(pageCharSizes: List<Int>, offset: Int): Int {
        if (pageCharSizes.isEmpty()) return -1
        if (offset <= 0) return 0
        var acc = 0
        pageCharSizes.forEachIndexed { i, size ->
            val span = if (size > 0) size else 1
            if (offset < acc + span) return i
            acc += span
        }
        return pageCharSizes.lastIndex
    }

    /** 注文首段比对头：去空白后取前 [length] 字，空正文回落空串。 */
    fun bodyHead(text: String, length: Int = 8): String =
        text.replace(spaceRegex, "").take(if (length > 0) length else 1)

    /**
     * 目标页自证：该页文本是否真的含有注文首段。
     *
     * 用途防「偏移口径错位 → 跳到不相干页」；自证失败一律不跳页，只开面板（不伪造可达）。
     */
    fun pageAccepts(pageText: String?, head: String): Boolean {
        if (head.isEmpty()) return true
        if (pageText.isNullOrEmpty()) return false
        return pageText.replace(spaceRegex, "").contains(head)
    }

    /**
     * 跨页跳转裁决：仅在「目标页有效 + 与当前页不同 + 目标页自证通过」时给决策。
     *
     * 同页（注文与上标同页）/ 目标页越界 / 自证失败 → null，调用侧只开面板不跳页。
     */
    fun decide(
        footnoteId: String,
        bodyStart: Int,
        currentPageIndex: Int,
        targetPageIndex: Int,
        targetAccepted: Boolean,
    ): FootnoteJumpDecision? {
        if (footnoteId.isBlank()) return null
        if (targetPageIndex < 0) return null
        if (targetPageIndex == currentPageIndex) return null
        if (!targetAccepted) return null
        return FootnoteJumpDecision(
            footnoteId = footnoteId,
            bodyStart = bodyStart,
            targetPageIndex = targetPageIndex,
        )
    }
}

/** 正文脚注上标引用在章正文里的跨度（闭区间，字符下标）。 */
data class FootnoteRefSpan(
    val id: String,
    val start: Int,
    val end: Int,
) {
    /** 点中判定：偏移落在跨度内即视为点上标。 */
    fun contains(offset: Int): Boolean = offset in start..end
}

/** 章内脚注索引：上标跨度 + 注文起始位 + 条目（条目正文与去重仍归 [InkFootnoteAnchor]）。 */
data class FootnoteChapterIndex(
    val refSpans: List<FootnoteRefSpan>,
    val bodyStartById: Map<String, Int>,
    val entries: List<FootnoteEntry>,
)

/** 跨页跳转决策：目标页序号 + 注文起始位（跳页位置取目标页章内起始位，见路由）。 */
data class FootnoteJumpDecision(
    val footnoteId: String,
    val bodyStart: Int,
    val targetPageIndex: Int,
)
