package io.legado.app.core.typeset.punct

/**
 * 标点五类：开标点 [Kind.OPEN]、闭标点 [Kind.CLOSE]、中点 [Kind.MIDDLE]、
 * 连字符 [Kind.HYPHEN]、引号 [Kind.QUOTE]；表外非标点落 [Kind.OTHER]。
 *
 * 口径：按码点判定（代理对由调用方先解成码点，本层不再拆 UTF-16 单元）；
 * 区间表与既有避头尾表同口径，只做分类，不做折行、不做悬挂决策。
 */
enum class Kind { OPEN, CLOSE, MIDDLE, HYPHEN, QUOTE, OTHER }

/**
 * 标点分类器：区间判定为主，单点表为辅；未知字符保守落 [Kind.OTHER]，不抛异常。
 */
object PunctClass {

    // —— 开标点：禁置于行尾的左括号 / 左书名号 ——
    private val openSingle = setOf(
        0x28, 0x5B, 0x7B,            // ASCII ( [ {
        0x3008, 0x300A, 0x3010, 0x3014, // 〈 《 【 〔
        0xFF08,                      // 全角 （
    )

    // —— 闭标点：禁置于行首的右括号 / 句读点 ——
    private val closeSingle = setOf(
        0x29, 0x5D, 0x7D,            // ASCII ) ] }
        0x2C, 0x2E, 0x3A, 0x3B, 0x3F, 0x21, // ASCII , . : ; ? !
        0x3001, 0x3002,              // 、 。
        0x3009, 0x300B, 0x3011, 0x3015, // 〉 》 】 〕
        0xFF01, 0xFF09, 0xFF0C, 0xFF0E, 0xFF1A, 0xFF1B, 0xFF1F, // 全角 ！ ） ， ． ： ； ？
        0x2026,                      // 省略号 …
    )

    // —— 中点：居中标点，两侧均可接字 ——
    private val middleRanges = listOf(
        0x00B7..0x00B7, // ·
        0x2022..0x2022, // •
        0x2027..0x2027, // ‧
        0x2024..0x2024, // ․
        0x30FB..0x30FB, // ・
    )

    // —— 连字符 / 破折号：不可断行拆分的短线族 ——
    private val hyphenRanges = listOf(
        0x002D..0x002D, // -
        0x2010..0x2015, // ‐ ‑ ‒ – — ―
        0x30FC..0x30FC, // ー
    )

    // —— 引号：含方向但开闭配对归 [PunctPair] 处理 ——
    private val quoteSingle = setOf(
        0x22, 0x27,                  // ASCII " '
        0x2018, 0x2019,              // ‘ ’
        0x201C, 0x201D,              // “ ”
        0x300C, 0x300D,              // 「 」
        0x300E, 0x300F,              // 『 』
        0xFF02, 0xFF07,              // 全角 ＂ ＇
    )

    /** 判定码点所属标点类；非标点返回 [Kind.OTHER]。 */
    fun classify(codePoint: Int): Kind = when {
        codePoint in quoteSingle -> Kind.QUOTE
        codePoint in openSingle -> Kind.OPEN
        codePoint in closeSingle -> Kind.CLOSE
        inRanges(codePoint, middleRanges) -> Kind.MIDDLE
        inRanges(codePoint, hyphenRanges) -> Kind.HYPHEN
        else -> Kind.OTHER
    }

    /** 是否属于五类标点之一（[Kind.OTHER] 不计）。 */
    fun isPunct(codePoint: Int): Boolean = classify(codePoint) != Kind.OTHER

    /** 某一类对应的码点区间（含单点表），供区间判定与调试回源。 */
    fun rangesOf(kind: Kind): List<IntRange> = when (kind) {
        Kind.MIDDLE -> middleRanges
        Kind.HYPHEN -> hyphenRanges
        else -> emptyList()
    }

    private fun inRanges(codePoint: Int, ranges: List<IntRange>): Boolean =
        ranges.any { codePoint in it }
}
