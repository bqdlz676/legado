package io.legado.app.core.lang

/**
 * 现代文分词结果类别（FU-125 派单口径下限五档）。
 *
 * 〔口径〕判不出来一律 [OTHER]；[PERSON] 只能由调用方注入的词典命中，本件不做人名猜测；
 * [PLACE] / [ORG] 在本件的 `Set<String>` 词典通道下没有类别出处，不臆造标注；[TIME]
 * 由内置日期 / 时刻规则判定，其余交 [OTHER]。
 */
enum class TokenKind {
    /** 人物（词典命中；词形归一由调用方负责）。 */
    PERSON,

    /** 地名（保留档；本件无类别注入通道，不产生）。 */
    PLACE,

    /** 机构 / 组织名（保留档；本件无类别注入通道，不产生）。 */
    ORG,

    /** 日期 / 时刻（内置规则可判的格式）。 */
    TIME,

    /** 兜底：未登录词、单字、拉丁数字串、标点与空白。 */
    OTHER,
}

/**
 * 一个分词结果。
 *
 * @property text 原文切片，不折叠、不改写、不去空白；
 * @property start 半开区间起点（含），UTF-16 code unit 下标；
 * @property end 半开区间终点（不含），与 [CharSequence] 下标口径一致；
 * @property kind 实体类别，见 [TokenKind]。
 */
data class Token(
    val text: String,
    val start: Int,
    val end: Int,
    val kind: TokenKind,
)

/**
 * 现代文轻量分词器（FU-125；纯 Kotlin 标准库，零 `android.*` 依赖、零 I/O、零全局可变、
 * 零随机、零系统时钟）。
 *
 * 〔干什么〕把一段现代文切成互不重叠、铺满 `[0, text.length)` 的 [Token] 序列：
 *  - 中文：在调用方词典上做正向最大匹配（词长 ≥2 优先）；词典未登录的汉字按单字回退 OTHER；
 *  - 连续 ASCII 字母 / 数字 / 连字符并为一个 token，归 OTHER；
 *  - 空白与标点各成一 token，归 OTHER，偏移不丢；
 *  - TIME：内置轻量规则可判「数字年[月[日]]」与「数字:数字[:数字]」，其余交 OTHER。
 *
 * 〔为什么这么切〕最大匹配在无模型约束下确定性最强；未登录单字回退保证不丢字、不空槽。
 * 类别判定分两层——词典层（PERSON，数据由调用方注入，本件不读 assets / 文件）与规则层
 * （TIME），两层都不中给 OTHER，不静默猜实体。
 *
 * 〔适用边界〕只服务现代文粗切；不做消歧、不做词性标注、不做繁简折叠。词典为空时退化为
 * 「中文按字、外文数字按串」，结果仍确定、可测、偏移铺满。实现为迭代循环，超长输入
 * （>10 万字符）不递归、不栈溢出。
 */
object ZhSegmenter {

    /**
     * 对 [text] 分词；空输入返回空列表。返回列表与原文逐字对齐：相邻 Token 的
     * `end == 下一 Token.start`，首尾分别落在 0 与 `text.length`。
     *
     * @param lexicon 已知人物名词表（规范词形；繁简折叠与归一由调用方负责）。
     */
    fun segment(text: String, lexicon: Set<String> = emptySet()): List<Token> {
        if (text.isEmpty()) return emptyList()
        val out = ArrayList<Token>()
        val n = text.length
        val maxDictLen = lexicon.maxOfOrNull { it.length } ?: 0
        var i = 0
        while (i < n) {
            // ① TIME 规则先行：日期 / 时刻可跨数字与汉字，先于词典与类别归并。
            val timeHit = matchTime(text, i, n)
            if (timeHit != null) {
                out.add(timeHit)
                i = timeHit.end
                continue
            }
            val c = text[i]
            when {
                isCjk(c) -> {
                    val dictHit = matchDict(text, i, n, lexicon, maxDictLen)
                    if (dictHit != null) {
                        out.add(dictHit)
                        i = dictHit.end
                    } else {
                        out.add(Token(c.toString(), i, i + 1, TokenKind.OTHER))
                        i++
                    }
                }
                isAsciiWordChar(c) -> {
                    var j = i
                    while (j < n && isAsciiWordChar(text[j])) j++
                    out.add(Token(text.substring(i, j), i, j, TokenKind.OTHER))
                    i = j
                }
                else -> {
                    // 空白与标点各成一 token，位置不丢。
                    out.add(Token(c.toString(), i, i + 1, TokenKind.OTHER))
                    i++
                }
            }
        }
        return out
    }

    /** 词典正向最大匹配：从 [i] 起取词典内最长前缀（词长 ≥2）；未命中返回 null。 */
    private fun matchDict(
        text: String,
        i: Int,
        n: Int,
        lexicon: Set<String>,
        maxDictLen: Int,
    ): Token? {
        if (maxDictLen < 2) return null
        var len = minOf(maxDictLen, n - i)
        while (len >= 2) {
            val sub = text.substring(i, i + len)
            if (lexicon.contains(sub)) {
                return Token(sub, i, i + len, TokenKind.PERSON)
            }
            len--
        }
        return null
    }

    /**
     * TIME 规则：`YYYY年[M月][D日]` 或 `HH:MM(:SS)?`。只认 ASCII 数字；
     * 格式不完整（只有数字没有年 / 冒号）返回 null，交上层类别归并。
     */
    private fun matchTime(text: String, i: Int, n: Int): Token? {
        val digitsEnd = consumeDigits(text, i, n)
        if (digitsEnd == i) return null

        // 日期：数字 + 年，月 / 日两段可选。
        if (digitsEnd < n && text[digitsEnd] == '年') {
            var j = digitsEnd + 1
            val monthEnd = consumeDigits(text, j, n)
            if (monthEnd > j && monthEnd < n && text[monthEnd] == '月') {
                j = monthEnd + 1
                val dayEnd = consumeDigits(text, j, n)
                if (dayEnd > j && dayEnd < n && text[dayEnd] == '日') {
                    j = dayEnd + 1
                }
            }
            return Token(text.substring(i, j), i, j, TokenKind.TIME)
        }

        // 时刻：数字 : 数字（: 秒可选）。
        if (digitsEnd < n && text[digitsEnd] == ':') {
            var j = digitsEnd + 1
            val minuteEnd = consumeDigits(text, j, n)
            if (minuteEnd == j) return null
            j = minuteEnd
            if (j < n && text[j] == ':') {
                val secondEnd = consumeDigits(text, j + 1, n)
                if (secondEnd > j + 1) j = secondEnd
            }
            return Token(text.substring(i, j), i, j, TokenKind.TIME)
        }
        return null
    }

    /** 吞连续 ASCII 数字，返回末位后下标；无数字返回 [i]。 */
    private fun consumeDigits(text: String, i: Int, n: Int): Int {
        var j = i
        while (j < n && text[j] in '0'..'9') j++
        return j
    }

    /** CJK 统一表意文字（基本区 + 扩展 A + 兼容表意文字）；不含中文标点。 */
    private fun isCjk(c: Char): Boolean =
        c.code in 0x4E00..0x9FFF || c.code in 0x3400..0x4DBF || c.code in 0xF900..0xFAFF

    /** ASCII 字母、数字与连字符；刻意不用 Char.isLetter，避免把 CJK 汉字吞进拉丁串。 */
    private fun isAsciiWordChar(c: Char): Boolean =
        c in '0'..'9' || c in 'a'..'z' || c in 'A'..'Z' || c == '-'
}
