package io.legado.app.core.a2.sent2

/**
 * 句子切分内核（sent2）：句末标点与收尾引号收口、省略号整体识别、缩写点 / 小数点不切、
 * 段落换行优先强制句界。
 *
 * 纯算口径：入参不可变，出参只读回执；不读系统时钟、不联网、不做 IO、不持线程、
 * 无可变全局。单趟扫描，同一输入产出唯一句列；所有偏移回源到原串下标。
 *
 * 切分规则：
 * - 句末标点：`。！？!?；;`；标点后紧跟的收尾引号 / 括号并入本句，不丢到下一句。
 * - 省略号：`……`、单字 `…`、连续三点及以上 ASCII 点整体识别，串内点号绝不按缩写点处理。
 * - 缩写点 / 小数点：ASCII `.` 两侧邻数字（3.14）或两侧邻字母（Mr.Smith）不切；
 *   `.` 后为空白 / 文末才按句末点号断句。
 * - 段落边界优先：遇 `\n` 立即强制句界；当前句无句末标点即按边界推定收口（ASSUMED）。
 * - 连续句末标点 / 收尾引号成簇吸收进当前句，不产生空句。
 */
object SentenceKernel2 {

    private val terminal = setOf('。', '！', '？', '!', '?', '；', ';')
    private val closingQuote = setOf('”', '’', '』', '」', '》', '〕', '〉', '"', ')', '】')
    private val openingQuote = setOf('“', '‘', '『', '「', '《', '〔', '〈', '(', '【')

    /**
     * 切分入口。
     *
     * @param source 待切原串
     * @param maxSentences 产出句数安全上限；超出时钳制为前 maxSentences 句，标 CLAMPED
     * @return 切分回执；源串纯空白时返回空表 INVALID
     */
    fun split(source: String, maxSentences: Int = Int.MAX_VALUE): SentReport2 {
        if (source.isBlank()) {
            return SentReport2(emptyList(), SentMark2.INVALID, 0, 0, 0, 0)
        }

        val n = source.length
        val sentences = mutableListOf<Sentence2>()
        var paraBreaks = 0
        var closingQuotes = 0
        var ellipses = 0
        var abbrevDots = 0

        var start = 0
        var hadTerminal = false
        var absorbedQuote = false
        var quoteDepth = 0

        fun flush(end: Int) {
            if (start < end) {
                sentences += Sentence2(
                    ordinal = sentences.size,
                    text = source.substring(start, end),
                    start = start,
                    endExclusive = end,
                    closedByTerminal = hadTerminal,
                    absorbedClosingQuote = absorbedQuote,
                )
            }
            start = end
            hadTerminal = false
            absorbedQuote = false
        }

        var i = 0
        while (i < n) {
            val c = source[i]

            // 省略号整体吞掉：…… / 单 … / 连续三点及以上 ASCII 点
            if (source.startsWith("……", i)) {
                ellipses++
                i += 2
                continue
            }
            if (c == '…') {
                ellipses++
                i++
                continue
            }
            if (c == '.' && i + 2 < n && source[i + 1] == '.' && source[i + 2] == '.') {
                var j = i
                while (j < n && source[j] == '.') j++
                ellipses++
                i = j
                continue
            }

            if (openingQuote.contains(c)) {
                quoteDepth++
                i++
                continue
            }
            if (closingQuote.contains(c)) {
                if (quoteDepth > 0) quoteDepth--
                absorbedQuote = true
                closingQuotes++
                i++
                continue
            }

            if (terminal.contains(c)) {
                hadTerminal = true
                var j = i + 1
                while (j < n && (terminal.contains(source[j]) || closingQuote.contains(source[j]))) {
                    if (closingQuote.contains(source[j])) {
                        absorbedQuote = true
                        closingQuotes++
                        if (quoteDepth > 0) quoteDepth--
                    }
                    j++
                }
                flush(j)
                i = j
                continue
            }

            if (c == '\n') {
                flush(i)
                paraBreaks++
                i++
                continue
            }
            if (c == '\r') {
                i++
                continue
            }

            if (c == '.') {
                val prevChar = if (i > 0) source[i - 1] else null
                val nextChar = if (i + 1 < n) source[i + 1] else null
                val decimal = prevChar?.isDigit() == true && nextChar?.isDigit() == true
                val letterJoin = prevChar?.isLetter() == true && nextChar?.isLetter() == true
                if (decimal || letterJoin) {
                    abbrevDots++
                    i++
                    continue
                }
                // 句末点号：后随空白或到文末才断；其余位置按缩写点留痕不切
                if (i + 1 == n || source[i + 1].isWhitespace()) {
                    hadTerminal = true
                    flush(i + 1)
                } else {
                    abbrevDots++
                }
                i++
                continue
            }

            i++
        }
        flush(n)

        // 总态收口：INVALID 已在入口返回；CLAMPED > ASSUMED > PLAIN
        var mark = SentMark2.PLAIN
        val assumed = sentences.any { !it.closedByTerminal }
        if (assumed) mark = SentMark2.ASSUMED

        var clamped = false
        if (sentences.size > maxSentences) {
            sentences.subList(maxSentences, sentences.size).clear()
            clamped = true
        }
        if (clamped) mark = SentMark2.CLAMPED

        return SentReport2(
            sentences = sentences.toList(),
            mark = mark,
            paragraphBreaks = paraBreaks,
            closingQuoteCount = closingQuotes,
            ellipsisCount = ellipses,
            abbrevDotCount = abbrevDots,
        )
    }
}
