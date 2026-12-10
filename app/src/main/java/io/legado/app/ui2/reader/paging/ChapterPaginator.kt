package io.legado.app.ui2.reader.paging

import io.legado.app.ui2.typo.metric.PxMetrics
import io.legado.app.ui2.typo.metric.firstLineIndent

/**
 * 新皮章节正文分页器（纯 Kotlin，零 Compose / 零老皮类依赖）。
 *
 * 输入：章节纯文本 + 一套已换算成 px 的排版度量 [PxMetrics] + 版心可用宽高（px）；
 * 输出：页列表 [PagedPage]，每页带源文本起始 / 结束字符偏移与逐行文本。
 *
 * 换行与分页口径（与老皮引擎的差异见交付报告）：
 *  - 断行：贪心填行；汉字 / 全角字符逐字为换行机会；拉丁字母 / 数字整词为换行机会，
 *    词放不下就整词移下一行；超长词（词宽超过一行容量）按字符强断成块；
 *  - 标点避头尾：收尾标点（。，、；：？！”’）】》… 等）不落行首，回挂上一行；
 *    起始标点（“‘（【《『「 等）不留行尾，整词移下行行首；
 *  - 首行缩进：段落首行按 [PxMetrics.indentPx] 缩进；对话行 / 短标题行经
 *    [firstLineIndent] 判定后缩进归零；
 *  - 分页：按行高整行累加，版心高放不下下一行时另起一页；不做段内孤行控制；
 *  - 超长字符：单字符宽度超过一行容量时仍放行（允许局部溢出），不进入死循环；
 *  - 空文本：返回一页空页（start = end = 0，无行），不留白不崩。
 */
object ChapterPaginator {

    /**
     * 对章节文本分页。
     *
     * @param text 章节纯文本（段落以 '\n' 分隔）；空串给空页兜底。
     * @param metrics px 口径度量：字号 / 行高 / 缩进 / 版心边距。
     * @param contentWidthPx 版心可用文字宽（px）；≤0 时按 1px 兜底，不出现负宽。
     * @param contentHeightPx 版心可用文字高（px）；≤0 时按一行高兜底。
     */
    fun paginate(
        text: String,
        metrics: PxMetrics,
        contentWidthPx: Float,
        contentHeightPx: Float,
    ): List<PagedPage> {
        val width = contentWidthPx.coerceAtLeast(1f)
        val lineHeight = metrics.lineHeightPx.coerceAtLeast(1f)
        val availableHeight = contentHeightPx.coerceAtLeast(lineHeight)

        val lines = breakIntoLines(text, metrics, width)

        if (lines.isEmpty()) {
            return listOf(PagedPage(index = 0, start = 0, end = 0, lines = emptyList()))
        }

        val pages = mutableListOf<PagedPage>()
        var pageLines = mutableListOf<PagedLine>()
        var usedHeight = 0f
        var pageIndex = 0

        for (line in lines) {
            if (pageLines.isNotEmpty() && usedHeight + lineHeight > availableHeight) {
                pages.add(PagedPage(pageIndex, pageLines.first().start, pageLines.last().end, pageLines))
                pageIndex++
                pageLines = mutableListOf()
                usedHeight = 0f
            }
            pageLines.add(line)
            usedHeight += lineHeight
        }
        if (pageLines.isNotEmpty()) {
            pages.add(PagedPage(pageIndex, pageLines.first().start, pageLines.last().end, pageLines))
        }
        return pages
    }

    /**
     * 按章节字符偏移定位所在页（0 基）。偏移落在页区间外时夹到首 / 末页；
     * 空页列表返回 0。
     */
    fun pageIndexForOffset(pages: List<PagedPage>, offset: Int): Int {
        if (pages.isEmpty()) return 0
        val safe = offset.coerceAtLeast(0)
        var hit = 0
        for ((index, page) in pages.withIndex()) {
            if (page.start <= safe) hit = index else break
        }
        return hit.coerceIn(0, pages.lastIndex)
    }

    /** 把章节文本按段落拆开，贪心断行，产出带源偏移的行列表。 */
    private fun breakIntoLines(
        text: String,
        metrics: PxMetrics,
        width: Float,
    ): List<PagedLine> {
        if (text.isEmpty()) return emptyList()
        val result = mutableListOf<PagedLine>()
        var cursor = 0

        text.split('\n').forEach { paragraph ->
            val paraStart = cursor
            val paraEnd = cursor + paragraph.length
            if (paragraph.isBlank()) {
                cursor = paraEnd + 1
                return@forEach
            }

            val indentEm = firstLineIndent(paragraph, metrics.paragraphIndentEm)
            // metrics.indentPx 已是“字号 × 缩进 em”的整值；缩进归零的对话 / 标题行取 0。
            val indentPx = if (indentEm > 0f) metrics.indentPx else 0f
            val tokens = tokenize(paragraph, paraStart, metrics)

            var lineTokens = mutableListOf<Token>()
            var lineWidth = 0f
            var firstLine = true

            fun flushLine() {
                if (lineTokens.isEmpty()) return
                val start = lineTokens.first().start
                val end = lineTokens.last().end
                result.add(
                    PagedLine(
                        text = lineTokens.joinToString("") { it.text },
                        start = start,
                        end = end,
                        paragraphStart = firstLine,
                    ),
                )
                lineTokens = mutableListOf()
                lineWidth = 0f
                firstLine = false
            }

            for (token in tokens) {
                val lineCapacity = if (firstLine) width - indentPx else width
                val fit = lineWidth + token.width <= lineCapacity

                when {
                    token is Token.Word && token.width > lineCapacity -> {
                        // 超长词：按字符强断，逐块成块放行；单字符仍超容量也放行。
                        flushLine()
                        forceSplitWord(token, lineCapacity).forEachIndexed { chunkIndex, chunk ->
                            result.add(
                                PagedLine(
                                    text = chunk.text,
                                    start = chunk.start,
                                    end = chunk.end,
                                    paragraphStart = firstLine && chunkIndex == 0,
                                ),
                            )
                            firstLine = false
                        }
                    }

                    lineTokens.isEmpty() -> {
                        lineTokens.add(token)
                        lineWidth = token.width
                    }

                    fit -> {
                        lineTokens.add(token)
                        lineWidth += token.width
                    }

                    else -> {
                        // 起始标点不留行尾：当前行收尾，标点随下一行行首。
                        if (token is Token.Open) {
                            flushLine()
                            lineTokens.add(token)
                            lineWidth = token.width
                        } else {
                            flushLine()
                            lineTokens.add(token)
                            lineWidth = token.width
                        }
                    }
                }
            }
            flushLine()
            cursor = paraEnd + 1
        }

        // 避头标点：行首收尾标点回挂上一行（允许上一行局部溢出）。
        return hangBackClosePunct(result)
    }

    /** 超长词按行容量切成字符块；最后一块不足容量自然收尾。 */
    private fun forceSplitWord(word: Token.Word, lineCapacity: Float): List<Token.Chunk> {
        val chunks = mutableListOf<Token.Chunk>()
        val codePoints = word.codePoints
        var i = 0
        while (i < codePoints.size) {
            var chunkWidth = 0f
            val start = word.start + i
            val builder = StringBuilder()
            var end = start
            while (i < codePoints.size) {
                val cp = codePoints[i]
                val charWidth = charWidth(cp, word.letterSpacingEm)
                if (builder.isNotEmpty() && chunkWidth + charWidth > lineCapacity) break
                builder.appendCodePoint(cp)
                chunkWidth += charWidth
                end = start + builder.length
                i++
            }
            chunks.add(Token.Chunk(builder.toString(), start, end))
        }
        return chunks
    }

    /** 行首收尾标点回挂上一行；第一行的行首标点保留不动。 */
    private fun hangBackClosePunct(lines: List<PagedLine>): List<PagedLine> {
        if (lines.size <= 1) return lines
        val out = mutableListOf<PagedLine>()
        for (line in lines) {
            val firstChar = line.firstCodePointOrNull()
            if (out.isNotEmpty() && firstChar != null && firstChar in CLOSE_PUNCT) {
                val prev = out.removeLast()
                val merged = prev.copy(
                    text = prev.text + line.text,
                    end = line.end,
                )
                out.add(merged)
            } else {
                out.add(line)
            }
        }
        return out
    }

    /** 切词：拉丁字母 / 数字整词成 token，其余单字成 token；空格独立成 token。 */
    private fun tokenize(paragraph: String, paraStart: Int, metrics: PxMetrics): List<Token> {
        val tokens = mutableListOf<Token>()
        val codePoints = paragraph.codePointList()
        var i = 0
        while (i < codePoints.size) {
            val cp = codePoints[i]
            when {
                cp.isWhitespaceCp() -> {
                    val ch = String(Character.toChars(cp))
                    tokens.add(Token.Space(ch, paraStart + i, paraStart + i + ch.length, cp, metrics.letterSpacingEm))
                    i++
                }

                cp.isLatinWordChar() -> {
                    val start = i
                    var width = 0f
                    while (i < codePoints.size && codePoints[i].isLatinWordChar()) {
                        width += charWidth(codePoints[i], metrics.letterSpacingEm)
                        i++
                    }
                    val text = codePoints.subList(start, i).let { cps ->
                        StringBuilder().apply { cps.forEach { appendCodePoint(it) } }.toString()
                    }
                    tokens.add(
                        Token.Word(
                            text = text,
                            start = paraStart + start,
                            end = paraStart + i,
                            cps = codePoints.subList(start, i),
                            letterSpacingEm = metrics.letterSpacingEm,
                            width = width,
                        ),
                    )
                }

                else -> {
                    val ch = String(Character.toChars(cp))
                    val token: Token = when {
                        cp in CLOSE_PUNCT -> Token.Close(ch, paraStart + i, paraStart + i + ch.length, cp, metrics.letterSpacingEm)
                        cp in OPEN_PUNCT -> Token.Open(ch, paraStart + i, paraStart + i + ch.length, cp, metrics.letterSpacingEm)
                        else -> Token.CharT(ch, paraStart + i, paraStart + i + ch.length, cp, metrics.letterSpacingEm)
                    }
                    tokens.add(token)
                    i++
                }
            }
        }
        return tokens
    }

    /** 单字符宽度（em 口径近似）：全角 / 汉字 1em，ASCII 0.56em，空白 0.5em，再加字距。 */
    private fun charWidth(codePoint: Int, letterSpacingEm: Float): Float {
        val em = when {
            codePoint.isWhitespaceCp() -> 0.5f
            codePoint in 0x20..0x7E -> 0.56f
            else -> 1.0f
        }
        return em + letterSpacingEm
    }

    private fun Int.isLatinWordChar(): Boolean =
        this in 'a'.code..'z'.code || this in 'A'.code..'Z'.code || this in '0'.code..'9'.code

    private fun Int.isWhitespaceCp(): Boolean =
        this == ' '.code || this == '\t'.code || this == '\n'.code || this == '\r'.code || this == 0x3000

    private fun String.codePointList(): List<Int> {
        val list = mutableListOf<Int>()
        var i = 0
        while (i < length) {
            val c1 = this[i]
            if (c1.isHighSurrogate() && i + 1 < length) {
                list.add(Character.toCodePoint(c1, this[i + 1]))
                i += 2
            } else {
                list.add(c1.code)
                i++
            }
        }
        return list
    }

    private sealed class Token {
        abstract val text: String
        abstract val start: Int
        abstract val end: Int
        abstract val letterSpacingEm: Float
        abstract val width: Float

        class CharT(
            override val text: String,
            override val start: Int,
            override val end: Int,
            val codePoint: Int,
            override val letterSpacingEm: Float,
        ) : Token() {
            override val width: Float = charWidthOf(codePoint, letterSpacingEm)
        }

        class Word(
            override val text: String,
            override val start: Int,
            override val end: Int,
            val cps: List<Int>,
            override val letterSpacingEm: Float,
            override val width: Float,
        ) : Token() {
            val codePoints: List<Int> get() = cps
        }

        class Space(
            override val text: String,
            override val start: Int,
            override val end: Int,
            val codePoint: Int,
            override val letterSpacingEm: Float,
        ) : Token() {
            override val width: Float = charWidthOf(codePoint, letterSpacingEm)
        }

        class Close(
            override val text: String,
            override val start: Int,
            override val end: Int,
            val codePoint: Int,
            override val letterSpacingEm: Float,
        ) : Token() {
            override val width: Float = charWidthOf(codePoint, letterSpacingEm)
        }

        class Open(
            override val text: String,
            override val start: Int,
            override val end: Int,
            val codePoint: Int,
            override val letterSpacingEm: Float,
        ) : Token() {
            override val width: Float = charWidthOf(codePoint, letterSpacingEm)
        }

        class Chunk(
            override val text: String,
            override val start: Int,
            override val end: Int,
        ) : Token() {
            override val letterSpacingEm: Float = 0f
            override val width: Float = 0f
        }

        protected fun charWidthOf(codePoint: Int, letterSpacingEm: Float): Float {
            val em = when {
                codePoint.isWhitespaceCp() -> 0.5f
                codePoint in 0x20..0x7E -> 0.56f
                else -> 1.0f
            }
            return em + letterSpacingEm
        }

        private fun Int.isWhitespaceCp(): Boolean =
            this == ' '.code || this == '\t'.code || this == '\n'.code || this == '\r'.code || this == 0x3000
    }

    /** 避头标点：不得出现在行首。 */
    private val CLOSE_PUNCT = setOf(
            '。', '，', '、', '；', '：', '？', '！', '”', '’', '）',
            '】', '》', '…', '·', '』', '」', '〉', '〕', '％',
            '.', ',', ';', ':', '?', '!', '"', '\'', ')', ']', '}', '%',
    ).map { it.code }.toSet()

    /** 避尾标点：不得留在行尾。 */
    private val OPEN_PUNCT = setOf(
        '“', '‘', '（', '【', '《', '『', '「', '〈', '〔',
        '"', '(', '[', '{',
    ).map { it.code }.toSet()
}

/** 分页结果中的一行：源文本偏移 + 是否为段落首行（首行走缩进）。 */
data class PagedLine(
    val text: String,
    val start: Int,
    val end: Int,
    val paragraphStart: Boolean,
) {
    /** 行首字符码点（用于避头判定；空行返回 null）。 */
    fun firstCodePointOrNull(): Int? {
        if (text.isEmpty()) return null
        val c1 = text[0]
        return if (c1.isHighSurrogate() && text.length > 1) {
            Character.toCodePoint(c1, text[1])
        } else {
            c1.code
        }
    }
}

/** 分页结果中的一页：0 基页序 + 源文本区间 + 逐行文本。 */
data class PagedPage(
    val index: Int,
    val start: Int,
    val end: Int,
    val lines: List<PagedLine>,
) {
    /** 本页是否无正文（空章兜底页）。 */
    val isEmpty: Boolean get() = lines.isEmpty()
}
