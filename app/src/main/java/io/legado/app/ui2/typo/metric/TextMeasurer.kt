package io.legado.app.ui2.typo.metric

/**
 * 纯函数断行器：中文按字断、英文按词断，并做避头尾处理。
 *
 * 规则：
 *  - 汉字 / 全角字符：逐字为换行机会；
 *  - 拉丁字母 / 数字：整词为换行机会，不把一个词拆到两行（超长词除外，见下）；
 *  - 收尾标点（。，、；：？！”’）】》… 等）不得出现在行首，回挂上一行；
 *  - 起始标点（“‘（【《『「 等）不得留在行尾，整词移下行；
 *  - 超长单词（词长超过一行容量）按字符强断成块；
 *  - 行首空格丢弃，行尾空格裁掉；空串返回空表，不崩。
 *
 * @param charsPerLine 一行可容纳的字宽；≤0 时返回空表兜底。
 */
class LineBreaker(val charsPerLine: Int) {

    fun breakLines(text: String): List<String> {
        if (charsPerLine <= 0 || text.isEmpty()) return emptyList()
        val tokens = tokenize(text)
        val lines = mutableListOf<MutableList<Token>>()
        var current = mutableListOf<Token>()
        var width = 0

        for (token in tokens) {
            when (token) {
                is Token.Space -> {
                    if (current.isEmpty()) continue
                    if (width < charsPerLine) {
                        current.add(token)
                        width++
                    }
                }

                is Token.Close -> {
                    if (current.isEmpty()) {
                        val prev = lines.lastOrNull()
                        if (prev != null) {
                            prev.add(token) // 避头：收尾标点回挂上一行
                            continue
                        }
                        current.add(token)
                        width = token.width
                    } else {
                        current.add(token)
                        width += token.width
                    }
                }

                is Token.Open -> {
                    // 避尾：起始标点不留在行尾，整词移到下一行行首
                    if (current.isNotEmpty()) {
                        lines.add(current)
                        current = mutableListOf()
                        width = 0
                    }
                    current.add(token)
                    width = token.width
                }

                else -> {
                    if (token.width > charsPerLine) {
                        forceSplit(token.text).forEach { chunk ->
                            if (current.isNotEmpty()) {
                                lines.add(current)
                                current = mutableListOf()
                                width = 0
                            }
                            current.add(Token.Word(chunk))
                            width = chunk.length
                        }
                    } else if (current.isEmpty()) {
                        current.add(token)
                        width = token.width
                    } else if (width + token.width <= charsPerLine) {
                        current.add(token)
                        width += token.width
                    } else {
                        lines.add(current)
                        current = mutableListOf()
                        width = 0
                        current.add(token)
                        width = token.width
                    }
                }
            }
        }
        if (current.isNotEmpty()) lines.add(current)
        return lines.map { line -> line.joinToString("") { it.text }.trimEnd() }
    }

    /** 超长词按行容量切块；最后一块不足容量自然收尾。 */
    private fun forceSplit(word: String): List<String> =
        word.chunked(charsPerLine)

    private fun tokenize(text: String): List<Token> {
        val out = mutableListOf<Token>()
        val wordBuf = StringBuilder()
        text.forEach { ch ->
            when {
                ch.isWhitespace() -> {
                    flushWord(wordBuf, out)
                    out.add(Token.Space(ch.toString()))
                }
                ch.isLatinWordChar() -> wordBuf.append(ch)
                else -> {
                    flushWord(wordBuf, out)
                    out.add(
                        when {
                            CLOSE_PUNCT.contains(ch) -> Token.Close(ch.toString())
                            OPEN_PUNCT.contains(ch) -> Token.Open(ch.toString())
                            else -> Token.CharT(ch.toString())
                        },
                    )
                }
            }
        }
        flushWord(wordBuf, out)
        return out
    }

    private fun flushWord(buf: StringBuilder, out: MutableList<Token>) {
        if (buf.isNotEmpty()) {
            out.add(Token.Word(buf.toString()))
            buf.clear()
        }
    }

    private fun Char.isLatinWordChar(): Boolean =
        this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9'

    private sealed class Token {
        abstract val text: String
        abstract val width: Int

        class CharT(override val text: String) : Token() {
            override val width: Int = 1
        }

        class Word(override val text: String) : Token() {
            override val width: Int = text.length
        }

        class Space(override val text: String) : Token() {
            override val width: Int = 1
        }

        class Close(override val text: String) : Token() {
            override val width: Int = 1
        }

        class Open(override val text: String) : Token() {
            override val width: Int = 1
        }
    }

    private companion object {
        /** 避头标点：不得出现在行首。 */
        val CLOSE_PUNCT = setOf(
            '。', '，', '、', '；', '：', '？', '！', '”', '’', '）',
            '】', '》', '…', '·', '』', '」', '〉', '〕', '％',
            '.', ',', ';', ':', '?', '!', '"', '\'', ')', ']', '}', '%',
        )

        /** 避尾标点：不得留在行尾。 */
        val OPEN_PUNCT = setOf(
            '“', '‘', '（', '【', '《', '『', '「', '〈', '〔',
            '"', '(', '[', '{',
        )
    }
}
