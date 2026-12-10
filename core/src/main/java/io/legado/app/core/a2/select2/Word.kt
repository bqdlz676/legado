package io.legado.app.core.a2.select2

/** 光标处字符所属的形态类别；词边界只在同类别内连续扩展。 */
enum class CharKind {
    /** 连续字：CJK 汉字或拉丁字母数字，成片构成可选词。 */
    WORD,

    /** 标点：句读、括号等非字非空符号，连续标点自成一片。 */
    PUNCT,

    /** 空白：空格、制表、换行等，连续空白自成一片。 */
    SPACE,

    /** 兜底类别：既非字也非标点空白的杂符，不与相邻任何类吞并。 */
    OTHER,
}

/**
 * 词边界扩展回执。
 *
 * @param start 扩展后半开区间起点（含）
 * @param end 扩展后半开区间终点（不含）
 * @param emptyInput 输入文本为空，返回空区间
 * @param capped 扩展结果超过上限，已钳到最大选区长度
 * @param kind 落点字符类别，上层可据此决定高亮形态
 */
data class WordRange(
    val start: Int,
    val end: Int,
    val emptyInput: Boolean,
    val capped: Boolean,
    val kind: CharKind,
) {
    /** 选区长度；空输入为 0。 */
    val length: Int get() = if (end > start) end - start else 0
}

/**
 * 词边界扩展：按中文连续性 / 标点 / 空白三态向两侧吞同类字符。
 *
 * 为什么按类别切段而不是按空格切：中文没有分词空格，词与词之间常直接相连；只有把
 * 汉字、标点、空白三类分开，才能在「一句中文」里圈出连续片段，而不是整句被一次选中。
 * 拉丁字母数字并入连续字类，与汉字同属 WORD，兼顾混排。
 */
object WordExpander {

    /**
     * 单次扩展的最大字数。
     * 为什么设上限：词典/专有名词极长时，整段吞入会把选区撑成一整行，高亮反而失真；
     * 超过上限先钳断，交上层二次拖拽微调。阈值随排版行宽口径调整时只改这里。
     */
    const val MAX_WORD: Int = 32

    /**
     * 把光标落点扩展成一个词区间。
     *
     * @param text 原文；空串直接返空区间并标 emptyInput
     * @param caret 光标偏移；越界钳回 [0, text.length)，落在末端时回退到末字符
     */
    fun extendWord(text: String, caret: Int): WordRange {
        if (text.isEmpty()) {
            return WordRange(0, 0, emptyInput = true, capped = false, kind = CharKind.OTHER)
        }

        val length = text.length
        var pos = caret
        if (pos < 0) pos = 0
        if (pos > length) pos = length
        if (pos == length) pos = length - 1

        val kind = kindOf(text[pos])
        var left = pos
        var right = pos + 1

        while (left > 0 && kindOf(text[left - 1]) == kind) left--
        while (right < length && kindOf(text[right]) == kind) right++

        var capped = false
        if (right - left > MAX_WORD) {
            // 超长先从右端钳断；落点偏左时也保证区间不越左界。
            right = left + MAX_WORD
            capped = true
        }
        return WordRange(left, right, emptyInput = false, capped = capped, kind = kind)
    }

    /** 字符类别判定：空白优先，标点次之，字（含 CJK 与字母数字）归连续字。 */
    private fun kindOf(c: Char): CharKind = when {
        c.isWhitespace() -> CharKind.SPACE
        isCjk(c) || c.isLetterOrDigit() -> CharKind.WORD
        isPunctuation(c) -> CharKind.PUNCT
        else -> CharKind.OTHER
    }

    /** CJK 统一表意文字区间；扩展识别中文连续成片的依据。 */
    private fun isCjk(c: Char): Boolean = c.code in 0x4E00..0x9FFF

    /** 非字非空即归标点：覆盖 ASCII 标点与常见中文句读符号。 */
    private fun isPunctuation(c: Char): Boolean = !c.isLetterOrDigit() && !c.isWhitespace()
}
