package io.legado.app.core.text.layout.selection

/**
 * 词元类别：决定双击扩选时左右两侧能不能并入当前词。
 *
 * 〔分工〕本件只按类别与虚词表定词界；字形切串、标点归属归上层排版件，
 * 本层不引用兄弟排版包，词表由上层注入。
 */
enum class TokenKind {

    /** 中文汉字：连续成串，虚词表命中的单字不向外并。 */
    CJK,

    /** 西文字母：与数字同串并入，遇空白 / 标点 / 中文断开。 */
    LATIN,

    /** 数字：与字母混排时并入同一词（编号、版本号、缩写后缀）。 */
    DIGIT,

    /** 空白：空格 / 制表；自身不进词，左右各自成词。 */
    WHITESPACE,

    /** 标点：自身不进词，作为词界断开。 */
    PUNCTUATION,
}

/**
 * 边界判定用词元：阅读序排列，带行 / 列归属供跨行跨列断词。
 *
 * [columnOrdinal] 竖排即列序；横排与 [lineOrdinal] 同口径即可，
 * 断词走哪一维由 [WordBoundary.vertical] 决定。
 */
data class BoundaryToken(
    val ordinal: Int,
    val char: String,
    val lineOrdinal: Int,
    val columnOrdinal: Int,
    val kind: TokenKind,
)

/**
 * 双击扩选的词界判定。
 *
 * 〔中文口径〕连续汉字成串；注入的虚词表（的 / 了 / 之 / 乎 / 者 / 也 …）命中的
 * 单字自成边界，既不并左也不并右，避免把虚字词尾拖进实词。虚词表为空时退回纯连续成串。
 *
 * 〔西文口径〕字母 / 数字连续段成词，空格、标点、中文均断词；西文内部连字符、
 * 撇号是否留词内归上层切串件，本件只按注入类别收口。
 *
 * 〔竖排口径〕扩选沿列序上下走，跨列即断；列序归属由 [BoundaryToken.columnOrdinal]
 * 携带，本件不做坐标换算。
 */
class WordBoundary(
    private val tokens: List<BoundaryToken>,
    private val stopwords: Set<String> = emptySet(),
    private val vertical: Boolean = false,
) {
    private val positionByOrdinal: Map<Int, Int> =
        tokens.withIndex().associate { (idx, token) -> token.ordinal to idx }

    /**
     * 取落点序号所在词的闭序号区间 `[first, last]`。
     * 序号不在表内返回 [IntRange.EMPTY]；空白 / 标点 / 落点本身为虚词单字，返回单点区间。
     */
    fun wordSpanAt(ordinal: Int): IntRange {
        val anchorIdx = positionByOrdinal[ordinal] ?: return IntRange.EMPTY
        val anchor = tokens[anchorIdx]
        if (anchor.kind == TokenKind.WHITESPACE || anchor.kind == TokenKind.PUNCTUATION) {
            return ordinal..ordinal
        }
        if (anchor.kind == TokenKind.CJK && anchor.char in stopwords) {
            return ordinal..ordinal
        }

        var first = anchorIdx
        var last = anchorIdx
        var left = anchorIdx - 1
        while (left >= 0 && merges(tokens[left + 1], tokens[left])) {
            first = left
            left -= 1
        }
        var right = anchorIdx + 1
        while (right < tokens.size && merges(tokens[right - 1], tokens[right])) {
            last = right
            right += 1
        }
        return tokens[first].ordinal..tokens[last].ordinal
    }

    /** 相邻两词元能否并为同一词：先同线 / 同列，再按类别与虚词表。 */
    private fun merges(a: BoundaryToken, b: BoundaryToken): Boolean {
        if (runKey(a) != runKey(b)) return false
        if (a.kind == TokenKind.CJK && b.kind == TokenKind.CJK) {
            // 虚词两侧都断：任一是虚词，相邻串不并入。
            if (a.char in stopwords || b.char in stopwords) return false
            return true
        }
        if (isLatinish(a.kind) && isLatinish(b.kind)) return true
        return false
    }

    /** 横排按行归并，竖排按列归并。 */
    private fun runKey(token: BoundaryToken): Int =
        if (vertical) token.columnOrdinal else token.lineOrdinal

    private fun isLatinish(kind: TokenKind): Boolean =
        kind == TokenKind.LATIN || kind == TokenKind.DIGIT
}
