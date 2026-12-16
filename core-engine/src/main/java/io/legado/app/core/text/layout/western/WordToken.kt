package io.legado.app.core.text.layout.western

/**
 * 词元类别：一条被切出来的串属于哪一类，决定它能不能在内部折行。
 *
 * 〔分工〕本件只做字符类切串与整串不可断标记；音节级候选断点归 [Hyphenator]，
 * 断点取舍归 [BreakChooser]，本件不引用兄弟排版包。
 */
enum class TokenKind {

    /** 西文词：字母序列（可含撇号与内部连字符），可按规则在音节处断。 */
    LATIN_WORD,

    /** 纯数字串：整数或小数，整串不折。 */
    NUMBER,

    /** 网址 / 邮箱整串：内部斜杠、点、连字符都是串的一部分，整串不折。 */
    URL,

    /** 编号 / 版本号：ISBN、章节编号、版本号等含分隔符的号码，整串不折。 */
    CODE,

    /** 数学式：字母、数字与运算符混排的式子，整串不折。 */
    FORMULA,

    /** 中文串：连续汉字段；按字断行的口径归上层断行件，本层只标类别。 */
    CJK_RUN,

    /** 空白：空格 / 制表 / 换行；折行机会落在空白之后，空白本身不进词宽。 */
    WHITESPACE,
}

/**
 * 切串后的最小单元。
 *
 * [isBreakable] 为 true 表示单元内部存在合法折行机会；URL / 编号 / 数字 / 公式
 * 一律 false——长串宁可溢出标出，也不劈成残段。
 */
data class WordToken(
    val text: String,
    val kind: TokenKind,
    val isBreakable: Boolean,
) {

    companion object {

        /**
         * 按字符类把一行文本切成词元序列。
         *
         * 识别顺序：空白 → 中文段 → 其余按非空白成段后再判 URL / 公式 / 编号 /
         * 数字 / 西文词。顺序不能反：编号里的连字符与点若先按字符类切碎，就丢了
         * 「整串不可断」这个标记。
         */
        fun tokenize(line: String): List<WordToken> {
            val out = mutableListOf<WordToken>()
            var i = 0
            val n = line.length
            while (i < n) {
                val c = line[i]
                when {
                    c.isWhitespace() -> {
                        val end = line.nextBoundary(i) { !it.isWhitespace() }
                        val text = line.substring(i, end)
                        out += WordToken(text, TokenKind.WHITESPACE, isBreakable = true)
                        i = end
                    }

                    isCjk(c) -> {
                        val end = line.nextBoundary(i) { !isCjk(it) }
                        val text = line.substring(i, end)
                        out += WordToken(text, TokenKind.CJK_RUN, isBreakable = true)
                        i = end
                    }

                    else -> {
                        val end = line.nextBoundary(i) { it.isWhitespace() }
                        val text = line.substring(i, end)
                        out += classify(text)
                        i = end
                    }
                }
            }
            return out
        }

        /** 对一个非空白成段做类别裁决。 */
        private fun classify(run: String): WordToken {
            val kind = when {
                looksLikeUrl(run) -> TokenKind.URL
                looksLikeFormula(run) -> TokenKind.FORMULA
                looksLikeCode(run) -> TokenKind.CODE
                run.all { it.isDigit() } -> TokenKind.NUMBER
                else -> TokenKind.LATIN_WORD
            }
            val breakable = kind == TokenKind.LATIN_WORD ||
                kind == TokenKind.CJK_RUN ||
                kind == TokenKind.WHITESPACE
            return WordToken(run, kind, isBreakable = breakable)
        }

        /** 网址：带协议头，或段内出现 `://`；邮箱形式含 `@` 且非中文段。 */
        private fun looksLikeUrl(run: String): Boolean {
            if ("://" in run) return true
            if (run.startsWith("http://") || run.startsWith("https://")) return true
            if (run.startsWith("ftp://") || run.startsWith("www.")) return true
            if (run.startsWith("mailto:")) return true
            return '@' in run && run.none { isCjk(it) }
        }

        /** 公式：含真运算符（不含连字符，连字符只算编号分隔符）且字母 / 数字混排。 */
        private fun looksLikeFormula(run: String): Boolean {
            val hasOperator = run.any { it in "+−×÷=^" }
            if (!hasOperator) return false
            val hasLetter = run.any { it.isLetter() }
            val hasDigit = run.any { it.isDigit() }
            return hasLetter && hasDigit
        }

        /** 编号：含连字符 / 点 / 冒号分隔符且至少一位数字，如 ISBN、版本号、章节号。 */
        private fun looksLikeCode(run: String): Boolean {
            val hasSeparator = run.any { it in "-.:—" }
            return hasSeparator && run.any { it.isDigit() }
        }

        private fun isCjk(c: Char): Boolean =
            c.code in 0x4E00..0x9FFF || c.code in 0x3400..0x4DBF

        private fun String.nextBoundary(from: Int, predicate: (Char) -> Boolean): Int {
            var k = from
            while (k < length && !predicate(this[k])) k++
            return k
        }
    }
}
