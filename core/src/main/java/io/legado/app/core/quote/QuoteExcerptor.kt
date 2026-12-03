package io.legado.app.core.quote

/**
 * 引文摘取纯函数内核：给定正文与字符选区，产出归一片段、起止偏移、跨段 / 截断标记与出处。
 *
 * 为什么存在：阅读层划词之后，引文要先剥掉首尾选区误带的空白与包裹标点、把内部空白归一，
 * 跨段选区保留分段但不合并，超长按上限截断并显式标 [QuoteExcerpt.truncated]（不许静默
 * 截断）；越界、空选区、身份缺失一律走 [ExcerptResult] 封闭分支。本件不读平台类型、不起
 * 线程、不写文件系统，纯 JVM 可被单测，接线层只负责把结果贴到批注 / 分享卡上。
 *
 * 〔口径冻结〕
 * - 偏移为字符偏移（0 起始，半开 [start, end)），与正文字符序列对齐，不按字节。
 * - 段界为 `\n` / `\r\n` / `\r`；跨段保留多段，段序与原文一致，不补省略号、不并段。
 * - 首尾剥离：段首 / 段尾的空白与包裹标点逐层剥掉；句内标点原样保留，只剥两端。
 * - 空白归一：段内连续空白（空格 / 制表 / 全角空格 / 换行残片）压成单个半角空格。
 * - 截断：软上限内截断保留 [QuoteExcerpt.truncated] = true；硬守卫上限之上整段拒绝为
 *   [ExcerptResult.TooLong]，不做前缀硬切。
 * - 校验顺序固定为：出处身份 → 几何非法 → 空选区 → 越界 → 硬守卫上限；首个失败即返回，
 *   保证同输入两次摘取走同一分支、结果确定。
 */
object QuoteExcerptor {

    /**
     * 引文软上限（字符数）：选区归一后超过该值截断到该长度，并标截断标记。
     *
     * 取值依据：沿用 core/annotate/AnnotationExport.kt:27 既有摘录长度上限先例 120 字，
     * 跨件口径不打架；规格 docs/落文-规格切片/切片-25-卡片设计规格.md:48 只给定稿字号，
     * 未单列摘数字数上限，故不另立数字。
     */
    const val MAX_EXCERPT_CHARS: Int = 120

    /**
     * 选区硬守卫上限（字符数）：原始选区超过该值整段拒绝为 [ExcerptResult.TooLong]，
     * 不做前缀截断。
     *
     * 兜底取值：对齐 core/anomaly/AnomalyLexicon.kt:166 `MAX_INPUT_CHARS = 2000` 的
     * 畸形大输入守卫先例；规格未给引文选区硬顶，取此值避免超大文本把纯 JVM 计算量顶爆。
     */
    const val HARD_MAX_SELECTION_CHARS: Int = 2000

    /** 段内需要压成单个半角空格的空白字符集（含全角空格、制表、换页）。 */
    private val WHITESPACE_CHARS = setOf(' ', '\t', '\u3000', '\r', '\n', '\u000C')

    /** 段首 / 段尾可剥离的包裹标点与句读标点；句内同字符原样保留。 */
    private val WRAP_PUNCTUATION = setOf(
        '「', '」', '『', '』', '“', '”', '‘', '’', '"', '\'',
        '(', ')', '（', '）', '【', '】', '《', '》', '〈', '〉',
        '。', '．', '、', ',', '，', ';', '；', ':', '：',
        '!', '！', '?', '？', '·', '…', '—', '-',
    )

    /**
     * 摘取入口：校验选区与出处 → 切段 → 剥首尾 / 归一空白 → 软上限截断 → 封装引文快照。
     *
     * @param text 章节正文全文；选区偏移相对它计算
     * @param start 选区起点字符偏移（含）
     * @param end 选区终点字符偏移（不含）
     * @param source 出处信息；书名空白落 [ReasonCode.SOURCE_INCOMPLETE]
     * @param maxChars 软上限字符数；默认 [MAX_EXCERPT_CHARS]，调用方一般无需覆写
     */
    fun excerpt(
        text: String,
        start: Int,
        end: Int,
        source: QuoteSourceInfo,
        maxChars: Int = MAX_EXCERPT_CHARS,
    ): ExcerptResult {
        if (source.bookTitle.isBlank()) {
            return ExcerptResult.Rejected(
                ReasonCode.SOURCE_INCOMPLETE,
                "书名为空，引文无回源身份（chapterIndex=${source.chapterIndex}）",
            )
        }
        if (start < 0 || end < 0 || end < start) {
            return ExcerptResult.Rejected(
                ReasonCode.INVALID_BOUNDS,
                "选区边界非法：start=$start，end=$end（须 0 ≤ start ≤ end）",
            )
        }
        if (end == start) {
            return ExcerptResult.EmptySelection
        }
        if (start > text.length || end > text.length) {
            return ExcerptResult.OutOfRange(start = start, end = end, textLength = text.length)
        }

        val raw = text.substring(start, end)
        if (raw.length > HARD_MAX_SELECTION_CHARS) {
            return ExcerptResult.TooLong(
                requested = raw.length,
                limit = HARD_MAX_SELECTION_CHARS,
                reason = "选区 ${raw.length} 字超过硬守卫上限 $HARD_MAX_SELECTION_CHARS 字，整段拒绝不截断",
            )
        }

        val rawSegments = splitParagraphs(raw, baseOffset = start)
        val cleaned = rawSegments.map { cleanSegment(it) }.filter { it.text.isNotEmpty() }
        if (cleaned.isEmpty()) {
            return ExcerptResult.EmptySelection
        }

        val crossParagraph = rawSegments.size > 1
        var truncated = false
        var segments = cleaned
        var plainText = joinPlain(cleaned)
        if (plainText.length > maxChars) {
            truncated = true
            val cut = truncateTo(cleaned, maxChars)
            segments = cut.segments
            plainText = cut.plainText
        }

        val excerpt = QuoteExcerpt(
            segments = segments,
            plainText = plainText,
            selectionStart = start,
            selectionEnd = end,
            crossParagraph = crossParagraph,
            truncated = truncated,
            source = source,
        )
        return ExcerptResult.Excerpted(excerpt)
    }

    /** 原始分段：按 `\n` / `\r\n` / `\r` 切段，各段记录相对原正文的起止偏移。 */
    private data class RawSegment(val text: String, val start: Int, val end: Int)

    /** 按硬段界扫描正文残片；段界字符不计入任何分段文本。 */
    private fun splitParagraphs(raw: String, baseOffset: Int): List<RawSegment> {
        val segments = mutableListOf<RawSegment>()
        var segStart = 0
        var i = 0
        fun flush(endExclusive: Int) {
            if (endExclusive > segStart) {
                segments += RawSegment(
                    text = raw.substring(segStart, endExclusive),
                    start = baseOffset + segStart,
                    end = baseOffset + endExclusive,
                )
            }
        }
        while (i < raw.length) {
            when {
                raw[i] == '\n' -> {
                    flush(i)
                    segStart = i + 1
                    i += 1
                }
                raw[i] == '\r' -> {
                    flush(i)
                    if (i + 1 < raw.length && raw[i + 1] == '\n') {
                        i += 2
                    } else {
                        i += 1
                    }
                    segStart = i
                }
                else -> i += 1
            }
        }
        flush(raw.length)
        return segments
    }

    /** 单段归一：剥首尾空白与包裹标点、压内部空白；返回带原偏移的干净分段。 */
    private fun cleanSegment(segment: RawSegment): ExcerptSegment {
        var text = segment.text
        text = text.trim { it in WHITESPACE_CHARS }
        text = peelWrapPunctuation(text)
        text = normalizeInnerWhitespace(text)
        text = peelWrapPunctuation(text)
        return ExcerptSegment(text = text, start = segment.start, end = segment.end)
    }

    /** 逐层剥掉段首 / 段尾的包裹标点；每层只剥一个字符，剥到非标点为止。 */
    private fun peelWrapPunctuation(text: String): String {
        var out = text
        while (out.isNotEmpty() && out.first() in WRAP_PUNCTUATION) {
            out = out.substring(1)
        }
        while (out.isNotEmpty() && out.last() in WRAP_PUNCTUATION) {
            out = out.substring(0, out.length - 1)
        }
        return out
    }

    /** 段内连续空白压成单个半角空格；压完再收一次首尾空白。 */
    private fun normalizeInnerWhitespace(text: String): String {
        val builder = StringBuilder(text.length)
        var lastWasSpace = false
        for (ch in text) {
            if (ch in WHITESPACE_CHARS) {
                if (!lastWasSpace && builder.isNotEmpty()) {
                    builder.append(' ')
                    lastWasSpace = true
                }
            } else {
                builder.append(ch)
                lastWasSpace = false
            }
        }
        return builder.toString().trim { it == ' ' }
    }

    /** 归一直文本：分段以单个换行连接，与展示口径一致。 */
    private fun joinPlain(segments: List<ExcerptSegment>): String =
        segments.joinToString("\n") { it.text }

    /** 软上限截断：按段序取用字符，超限段在字符边界切开；切口不落在 UTF-16 代理对中间。 */
    private fun truncateTo(
        segments: List<ExcerptSegment>,
        maxChars: Int,
    ): TruncatedSegments {
        val out = mutableListOf<ExcerptSegment>()
        var used = 0
        var first = true
        for (segment in segments) {
            if (used >= maxChars) break
            val separatorLen = if (first) 0 else 1
            val room = maxChars - used - separatorLen
            if (room <= 0) break
            val take = safeTake(segment.text, room)
            if (take.isNotEmpty()) {
                out += segment.copy(text = take)
                used += separatorLen + take.length
            }
            first = false
        }
        return TruncatedSegments(segments = out, plainText = joinPlain(out))
    }

    /** 取前 [n] 个字符；末位若是低代理则回退一位，避免把代理对切成两半。 */
    private fun safeTake(source: String, n: Int): String {
        var count = n.coerceAtMost(source.length)
        if (count > 0 && source[count - 1].code in 0xDC00..0xDFFF) {
            count -= 1
        }
        return source.substring(0, count)
    }

    /** 截断后的分段与直文本配对返回。 */
    private data class TruncatedSegments(val segments: List<ExcerptSegment>, val plainText: String)
}
