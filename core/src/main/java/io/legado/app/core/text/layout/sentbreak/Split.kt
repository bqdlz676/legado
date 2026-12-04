package io.legado.app.core.text.layout.sentbreak

/**
 * 句子附加标记：切句、合并两个阶段共用同一套标记位，便于统计汇总。
 */
enum class SentenceFlag {

    /** 句内开标点到句尾仍未闭合：宁可整段并入本句，也不切出孤立引号。 */
    UNCLOSED,

    /** 过短句与相邻句合并后保留在结果中。 */
    SHORT_MERGED,

    /** 短句尝试合并但合并后超上限，按口径保留短句未并。 */
    REFUSED,
}

/**
 * 一句原文切片：[text] 由原文 [start, end) 半开区间直摘，不补字、不丢字。
 *
 * [flags] 为该句在切分 / 合并阶段累积的附加标记；偏移回源到原文。
 */
data class Sentence(
    val text: String,
    val start: Int,
    val end: Int,
    val flags: Set<SentenceFlag> = emptySet(),
) {

    /** 句长：按切片区间计，与 [text] 字符数一致。 */
    val length: Int get() = end - start
}

/**
 * 句界切分：把一段原文切成句序列。
 *
 * 断句口径：
 * - 遇终止符立即断句；西文句点 `.` 后须跟西文空格（或到文末）才断，避免 `3.14` 被拆；
 *   叹号 / 问号不夹在数字里，不受此限。
 * - 终止符后紧跟的收尾引号 / 括号并入本句，后半引号不许丢到下一句。
 * - 开标点在句内未闭合时不在此处断句，整段并入当前句并标 [SentenceFlag.UNCLOSED]。
 * - 输出句序列按区间首尾相接，所有句子拼接逐字等于原文（由切片区间保证）。
 */
object Split {

    fun split(text: String): List<Sentence> {
        if (text.isEmpty()) return emptyList()

        val sentences = mutableListOf<Sentence>()
        val openStack = ArrayDeque<Char>()
        var start = 0
        var i = 0
        val n = text.length

        fun closeSentence(endExclusive: Int) {
            if (endExclusive <= start) return
            val flags = if (openStack.isNotEmpty()) {
                setOf(SentenceFlag.UNCLOSED)
            } else {
                emptySet()
            }
            sentences.add(Sentence(text.substring(start, endExclusive), start, endExclusive, flags))
        }

        while (i < n) {
            val ch = text[i]
            when {
                Marker.isOpener(ch) -> {
                    openStack.addLast(ch)
                    i++
                }

                Marker.isCloser(ch) -> {
                    if (openStack.isNotEmpty() && Marker.isPair(openStack.last(), ch)) {
                        openStack.removeLast()
                    }
                    i++
                }

                Marker.isTerminal(ch) -> {
                    // 西文句点保护：后非空格且不到文末，视为数字小数点 / 缩写点，不断句。
                    val isWesternDot = ch == '.'
                    val next = if (i + 1 < n) text[i + 1] else null
                    val dotGuarded = !isWesternDot || next == null || next == ' '
                    if (!dotGuarded) {
                        i++
                        continue
                    }

                    var end = i + 1
                    // 收尾引号括号并入本句；同步出栈，保持配对平衡。
                    while (end < n && Marker.isCloser(text[end])) {
                        if (openStack.isNotEmpty() && Marker.isPair(openStack.last(), text[end])) {
                            openStack.removeLast()
                        }
                        end++
                    }

                    // 开标点未闭合：不在此句界切开，整段并入当前句，留到文末统一标 unclosed。
                    if (openStack.isNotEmpty()) {
                        i = end
                        continue
                    }

                    closeSentence(end)
                    start = end
                    i = end
                }

                else -> i++
            }
        }

        if (start < n) closeSentence(n)
        return sentences
    }
}
