package io.legado.app.core.lang

/**
 * 书名 / 作者拆分纯 JVM 内核（纯规则、零平台依赖、确定性；不调 `java.util.Locale` 隐式解析，
 * 不读文件 / 网络 / 时钟 / 全局状态；同输入两次调用逐字段一致，命中位置按扫描序确定，不依赖
 * 哈希序）。
 *
 * 〔本件定位〕给定一段原始标题串，完成：空 / 全空白 / 超上限拒绝 → 按分隔符优先序找最左命中 →
 * 段两侧空白归一 → 段空 / 段超上限拒绝 → 输出三态封闭结论。只把「书名 · 作者」形式的标题串
 * 拆成两段并回报所用分隔符与置信度档；不做书源规则抓取、不做繁简 / 全半角归一、不做脚本切段、
 * 不改写段内空白与标点形态。
 *
 * 〔分隔符优先序〕书名号包裹 [BookMetaSeparator.TITLE_QUOTES] > 破折号
 * [BookMetaSeparator.DASH] > 间隔号 [BookMetaSeparator.INTERPUNCT] > 括号补充
 * [BookMetaSeparator.PAREN_SUPPLEMENT] > 冒号 [BookMetaSeparator.COLON]。优先序命中即收口，
 * 不再让低优先序类型参与；同一类型内取最左命中。
 *
 * 〔规格锚点〕分隔符字符表与字数上限在 `docs/落文-规格切片/`、`docs/落文-设计规格.md` 中均无
 * 书目元数据拆分条目命中（已实读 grep「书名 / 作者 / 间隔号 / 破折号 / 书名号 / 书目元数据」）；
 * 语境旁证仅 `docs/落文-规格切片/切片-25-卡片设计规格.md:36`「作者·年份」用间隔号作署名间隔、
 * `docs/落文-规格切片/切片-27-国学宇宙观层.md:641`《礼记·月令·孟春》展示书名号包裹且书名内含
 * 间隔号。阈值属本件兜底口径：原文窗口 [MAX_TEXT_LENGTH] 与单段窗口 [MAX_SEGMENT_LENGTH]
 * 取元数据短串量级（普通书名 ≤ 数十码点、署名 ≤ 十余码点，留双倍余量），不沿用正文清洗的
 * 两百万字符窗口（见同包 `TextNormalizer.kt:59`）；超长即显式拒绝、不截断当完整结果。阈值集中
 * 在本件常量表，别处不另造魔法数。
 *
 * 〔与相邻件分工〕[TextNormalizer] 管正文行首行尾空白去除、叠字标点与破折号省略号归一；
 * [PunctWidthNormalizer] 管标点全半宽归一；[ScriptRunSplitter] 管混排脚本切段。本件只认标题串
 * 内的署名分界，不回改上述归一结论；上游应先跑正文 / 标点归一，再调本件拆元数据。
 */
object BookMetaSplitter {

    /** 原文码点（Unicode code point）上限；超出显式拒绝，不截断、不继续扫描（兜底口径）。 */
    const val MAX_TEXT_LENGTH: Int = 200

    /** 单个成品段码点上限；书名段或作者段超出即显式拒绝（兜底口径）。 */
    const val MAX_SEGMENT_LENGTH: Int = 60

    /** 书名号开括号：直角双书名号《与单书名号〈。 */
    private val QUOTE_OPEN = charArrayOf('《', '〈')

    /** 破折号字符表：em dash `—`、en dash `–`、半角连字符 `-`；连续横杠串整体作一个分界。 */
    private val DASH_CHARS = charArrayOf('—', '–', '-')

    /** 间隔号字符表：中文间隔号 `·` 与片假名中间点 `・`。 */
    private val INTERPUNCT_CHARS = charArrayOf('·', '・')

    /** 冒号字符表：全角 `：` 与半角 `:`。 */
    private val COLON_CHARS = charArrayOf('：', ':')

    /** 一次原始命中：归一前两段原文、分隔符类型与分隔符首码元下标（内部口径，供匹配链传递）。 */
    private data class RawHit(
        val titleRaw: String,
        val authorRaw: String,
        val separator: BookMetaSeparator,
        val index: Int,
    )

    /**
     * 拆分主入口：纯函数，返回三态封闭结论；同输入两次调用逐字段一致。
     *
     * @param text 待拆分原始标题串；空串 / 全空白 / 超上限落 [BookMetaState.Rejected]，
     * 不做清洗与裁剪。
     */
    fun split(text: String): BookMetaState {
        val events = mutableListOf<BookMetaEvent>()

        if (text.isEmpty()) {
            val detail = "原文为空串，无可拆分内容"
            events.add(BookMetaEvent.Rejected(BookMetaRejectReason.EMPTY, detail))
            return BookMetaState.Rejected(text, BookMetaRejectReason.EMPTY, detail, events.toList())
        }
        if (text.isBlank()) {
            val detail = "原文仅含空白字符，无书名 / 作者可拆分"
            events.add(BookMetaEvent.Rejected(BookMetaRejectReason.EMPTY, detail))
            return BookMetaState.Rejected(text, BookMetaRejectReason.EMPTY, detail, events.toList())
        }

        val totalCodePoints = text.codePointCount(0, text.length)
        if (totalCodePoints > MAX_TEXT_LENGTH) {
            val detail = "原文码点数 $totalCodePoints 超过上限 $MAX_TEXT_LENGTH"
            events.add(BookMetaEvent.Rejected(BookMetaRejectReason.OVERLONG, detail))
            return BookMetaState.Rejected(text, BookMetaRejectReason.OVERLONG, detail, events.toList())
        }

        val hit = matchQuote(text)
            ?: matchDash(text)
            ?: matchInterpunct(text)
            ?: matchParen(text)
            ?: matchColon(text)

        if (hit == null) {
            events.add(BookMetaEvent.NoSeparatorHit(text))
            return BookMetaState.TitleOnly(text.trim(), events.toList())
        }

        events.add(BookMetaEvent.SeparatorMatched(hit.separator, hit.index))

        val bookTitle = hit.titleRaw.trim()
        val author = hit.authorRaw.trim()

        if (bookTitle.isEmpty()) {
            val detail = "书名段在分隔符左侧归一后为空"
            events.add(BookMetaEvent.Rejected(BookMetaRejectReason.EMPTY_TITLE, detail))
            return BookMetaState.Rejected(text, BookMetaRejectReason.EMPTY_TITLE, detail, events.toList())
        }
        if (author.isEmpty()) {
            val detail = "作者段在分隔符右侧归一后为空"
            events.add(BookMetaEvent.Rejected(BookMetaRejectReason.EMPTY_AUTHOR, detail))
            return BookMetaState.Rejected(text, BookMetaRejectReason.EMPTY_AUTHOR, detail, events.toList())
        }

        val titlePoints = bookTitle.codePointCount(0, bookTitle.length)
        val authorPoints = author.codePointCount(0, author.length)
        if (titlePoints > MAX_SEGMENT_LENGTH || authorPoints > MAX_SEGMENT_LENGTH) {
            val detail = "成品段码点数（书名 $titlePoints / 作者 $authorPoints）超过单段上限 $MAX_SEGMENT_LENGTH"
            events.add(BookMetaEvent.Rejected(BookMetaRejectReason.OVERLONG, detail))
            return BookMetaState.Rejected(text, BookMetaRejectReason.OVERLONG, detail, events.toList())
        }

        events.add(BookMetaEvent.SegmentsTrimmed(bookTitle, author))
        return BookMetaState.Split(
            bookTitle = bookTitle,
            author = author,
            separator = hit.separator,
            confidence = confidenceOf(hit.separator),
            events = events.toList(),
        )
    }

    /**
     * 分隔符 → 置信度档映射（内部口径，对外只读档表）；[BookMetaSeparator.NONE] 属仅书名态，
     * 不分配置信度，传入即内部不变量违例。
     */
    internal fun confidenceOf(separator: BookMetaSeparator): MetaConfidence = when (separator) {
        BookMetaSeparator.TITLE_QUOTES -> MetaConfidence.HIGH
        BookMetaSeparator.DASH,
        BookMetaSeparator.INTERPUNCT,
        BookMetaSeparator.PAREN_SUPPLEMENT -> MetaConfidence.MEDIUM
        BookMetaSeparator.COLON -> MetaConfidence.LOW
        BookMetaSeparator.NONE -> error("仅书名态不分配置信度档")
    }

    /** 书名号包裹：开括号须在串首，配对闭括号之前为书名，闭括号后剩余为作者。 */
    private fun matchQuote(text: String): RawHit? {
        val openIdx = text.indexOfAny(QUOTE_OPEN)
        if (openIdx != 0) return null
        val openChar = text[openIdx]
        val closeChar = if (openChar == '《') '》' else '〉'
        val closeIdx = text.indexOf(closeChar, openIdx + 1)
        if (closeIdx < 0) return null
        return RawHit(
            titleRaw = text.substring(openIdx + 1, closeIdx),
            authorRaw = text.substring(closeIdx + 1),
            separator = BookMetaSeparator.TITLE_QUOTES,
            index = closeIdx,
        )
    }

    /** 破折号：最左横杠字符起、连续横杠串整体作分界；串前为书名，串后为作者。 */
    private fun matchDash(text: String): RawHit? {
        val startIdx = text.indexOfAny(DASH_CHARS)
        if (startIdx < 0) return null
        var endIdx = startIdx
        while (endIdx < text.length && text[endIdx] in DASH_CHARS) {
            endIdx++
        }
        return RawHit(
            titleRaw = text.substring(0, startIdx),
            authorRaw = text.substring(endIdx),
            separator = BookMetaSeparator.DASH,
            index = startIdx,
        )
    }

    /** 间隔号：最左 `·` / `・` 为分界；符号两侧分别为书名与作者。 */
    private fun matchInterpunct(text: String): RawHit? {
        val idx = text.indexOfAny(INTERPUNCT_CHARS)
        if (idx < 0) return null
        return RawHit(
            titleRaw = text.substring(0, idx),
            authorRaw = text.substring(idx + 1),
            separator = BookMetaSeparator.INTERPUNCT,
            index = idx,
        )
    }

    /** 括号补充：串尾成对圆括号内为作者；按同型括号配平回扫，嵌套同型括号计入深度。 */
    private fun matchParen(text: String): RawHit? {
        val closeIdx = text.lastIndexOfAny(charArrayOf('）', ')'))
        if (closeIdx < 0) return null
        val closeChar = text[closeIdx]
        val openChar = if (closeChar == '）') '（' else '('
        if (text.substring(closeIdx + 1).isNotBlank()) return null

        var depth = 1
        var openIdx = closeIdx - 1
        while (openIdx >= 0 && depth > 0) {
            when (text[openIdx]) {
                closeChar -> depth++
                openChar -> depth--
            }
            if (depth == 0) break
            openIdx--
        }
        if (depth != 0 || openIdx < 0) return null

        return RawHit(
            titleRaw = text.substring(0, openIdx),
            authorRaw = text.substring(openIdx + 1, closeIdx),
            separator = BookMetaSeparator.PAREN_SUPPLEMENT,
            index = openIdx,
        )
    }

    /** 冒号：最左全角 / 半角冒号为分界；歧义最大，置信度最低。 */
    private fun matchColon(text: String): RawHit? {
        val idx = text.indexOfAny(COLON_CHARS)
        if (idx < 0) return null
        return RawHit(
            titleRaw = text.substring(0, idx),
            authorRaw = text.substring(idx + 1),
            separator = BookMetaSeparator.COLON,
            index = idx,
        )
    }
}
