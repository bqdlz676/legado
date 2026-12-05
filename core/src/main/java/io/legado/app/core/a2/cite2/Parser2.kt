package io.legado.app.core.a2.cite2

/**
 * 引文出处解析核心件：书名号 / 括注解析、卷次与页码抽取、锚点规范化、歧义标注。
 *
 * 为什么书名缺失直接判非法而不是留空挂接：没有书名出处无法回源定位，形同虚设；卷次、
 * 页码是精确定位项，缺只降精度不废出处。多书名、无定位项、括号不配对三类情形标歧义，
 * 交上层人工复核，解析层不替读者选定哪一本。
 */
object CiteParser2 {

    /** 书名号开括号：中文双角 / 单角 / 双引号式。 */
    private val BOOK_OPENS = setOf('《', '「', '『')

    /** 书名号闭括号：与开括号成对收口。 */
    private val BOOK_CLOSES = setOf('》', '」', '』')

    /** 括注开括号（全角 / 半角）。 */
    private val NOTE_OPENS = setOf('（', '(')

    /** 括注闭括号（全角 / 半角）。 */
    private val NOTE_CLOSES = setOf('）', ')')

    /** 卷次定位字：汉字数字 + 干支式虚词。 */
    private val LOCATOR_EXTRA = setOf('之', '十', '百', '零', '一', '二', '三', '四', '五', '六', '七', '八', '九')

    /**
     * 解析一条引文出处。
     *
     * @param raw 待解析原文
     */
    fun parse(raw: String): CiteParseResult2 {
        val text = raw.trim()
        if (text.isEmpty()) {
            return CiteParseResult2(ref = null, bracketNotes = emptyList(), titleCount = 0, mark = CiteMark2.INVALID)
        }

        val titles = extractAll(text, BOOK_OPENS, BOOK_CLOSES)
        val notes = extractAll(text, NOTE_OPENS, NOTE_CLOSES)
        if (titles.isEmpty()) {
            return CiteParseResult2(ref = null, bracketNotes = notes, titleCount = 0, mark = CiteMark2.INVALID)
        }

        val title = titles.first().trim()
        val (chapter, chapterClamped) = extractChapter(text)
        val (page, pageClamped) = extractPage(text)
        val anchor = normalizeAnchor(title, chapter, page)

        val unmatched = bracketUnbalanced(text)
        val ambiguous = titles.size >= 2 || (chapter == null && page == null) || unmatched
        val clamped = chapterClamped || pageClamped

        val mark = when {
            clamped -> CiteMark2.CLAMPED
            ambiguous -> CiteMark2.ASSUMED
            else -> CiteMark2.PLAIN
        }
        val ref = CiteRef2(
            title = title,
            bracket = bracketLabel(text),
            chapter = chapter,
            page = page,
            anchor = anchor,
            ambiguous = ambiguous,
            invalid = false,
        )
        return CiteParseResult2(ref, notes, titles.size, mark)
    }

    /**
     * 锚点规范化：去首尾空白、压缩内部空白与全角空格，按 `书名|卷次|页码` 拼合。
     */
    fun normalizeAnchor(title: String, chapter: String?, page: String?): String {
        val clean = title.trim().replace("　", "").replace(Regex("\\s+"), "")
        return "$clean|${chapter.orEmpty()}|${page.orEmpty()}"
    }

    /** 抽取括号对之间的内容；保序，不跨对嵌套。 */
    private fun extractAll(text: String, opens: Set<Char>, closes: Set<Char>): List<String> {
        val out = mutableListOf<String>()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c in opens) {
                val close = text.indexOfAny(closes.toCharArray(), i + 1)
                if (close >= 0) {
                    out.add(text.substring(i + 1, close))
                    i = close + 1
                    continue
                }
            }
            i++
        }
        return out
    }

    /** 卷次抽取：兼容「卷三」「第三卷」两种体例；返卷次与是否钳制。 */
    private fun extractChapter(text: String): Pair<String?, Boolean> {
        val juan = text.indexOf('卷')
        if (juan >= 0) {
            val tail = text.substring(juan + 1).takeWhile { isLocatorChar(it) }
            if (tail.isNotEmpty()) return tail to false
            if (juan + 1 < text.length && !isLocatorChar(text[juan + 1])) return null to true
        }
        val di = text.indexOf('第')
        if (di >= 0) {
            val close = text.indexOf('卷', di + 1)
            if (close > di) {
                val inner = text.substring(di + 1, close).takeWhile { isLocatorChar(it) }
                if (inner.isNotEmpty()) return inner to false
            }
        }
        return null to false
    }

    /** 页码抽取：兼容「页12」「P.12」「p12」；返页码与是否钳制。 */
    private fun extractPage(text: String): Pair<String?, Boolean> {
        val ye = text.indexOf('页')
        if (ye >= 0) {
            val tail = text.substring(ye + 1).takeWhile { it.isDigit() || isCjk(it) }
            if (tail.isNotEmpty()) return tail to false
            if (ye + 1 < text.length) return null to true
        }
        text.forEachIndexed { i, c ->
            if ((c == 'p' || c == 'P') && i + 1 < text.length) {
                var k = i + 1
                if (text[k] == '.') k++
                val digits = text.substring(k).takeWhile { it.isDigit() }
                if (digits.isNotEmpty()) return digits to false
            }
        }
        return null to false
    }

    /** 书名号体例标注：取文本中首个开括号对应体例。 */
    private fun bracketLabel(text: String): String = when (text.firstOrNull { it in BOOK_OPENS }) {
        '《' -> "《》"
        '「' -> "「」"
        '『' -> "『』"
        else -> ""
    }

    /** 书名号开闭括号计数不等即视为不配对。 */
    private fun bracketUnbalanced(text: String): Boolean {
        val opens = text.count { it in BOOK_OPENS }
        val closes = text.count { it in BOOK_CLOSES }
        return opens != closes
    }

    /** 卷次定位字：数字、汉字数字与虚词；其余字符视为定位失败。 */
    private fun isLocatorChar(c: Char): Boolean =
        c.isDigit() || isCjk(c) || c in LOCATOR_EXTRA

    /** CJK 统一表意文字基本平面判定。 */
    private fun isCjk(char: Char): Boolean = char.code in 0x4E00..0x9FFF
}
