package io.legado.app.core.a2

/**
 * 现代文分词结果类别。
 *
 * 〔为什么只有五档〕FU-125 派单口径下限：PERSON/PLACE/ORG/TIME/OTHER；判不出来
 * 一律 OTHER。PERSON/PLACE/ORG 只能由调用方注入的词典命中，本件不做人名猜测——
 * 无模型无词典时猜实体必然误标，降级不如不标。
 */
enum class TokenKind {
    /** 人物（词典命中，词形由调用方归一）。 */
    PERSON,

    /** 地名（词典命中）。 */
    PLACE,

    /** 机构 / 组织名（词典命中）。 */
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
 * 现代文轻量分词器（FU-125，挂载点 D15；纯 Kotlin 标准库，零 `android.*`
 * 依赖、零协程调度、零 I/O）。
 *
 * 〔干什么〕把一段现代文切成互不重叠、铺满 `[0, text.length)` 的 [Token] 序列：
 *  - 中文：在调用方词典上做正向最大匹配；词典未登录的汉字按单字回退 OTHER；
 *  - 拉丁字母 / 阿拉伯数字：连续串合成一个词，整串先查词典，命中按词典类别；
 *  - 标点 / 空白：连续同片合并为一个 OTHER 切片，保留原偏移供上层回源；
 *  - TIME：内置轻量规则可判「数字日期」与「数字时刻」，其余交词典与 OTHER。
 *
 * 〔为什么这么切〕最大匹配在无模型约束下确定性最强；未登录单字回退保证不丢字、
 * 不空槽；类别判定分两层——词典层（PERSON/PLACE/ORG，数据由 FU-128 装载件注入，
 * 本件不读 assets / 文件）与规则层（TIME），两层都不中给 OTHER，不静默猜实体。
 *
 * 〔适用边界〕只服务现代文粗切：古文断句归 `ProsodySentenceSplitter`；本件不做
 * 消歧、不做词性标注、不做繁简折叠。词典为空时退化为「中文按字、外文数字按串」，
 * 结果仍确定、可测、偏移铺满。规则层只认 ASCII 数字；中文数字日期（如一九四九年）
 * 不在本件口径，留给后续规则扩充。
 *
 * @param lexicon 已知词 → 实体类别；键为规范词形，繁简折叠与归一由调用方负责。
 */
class ZhSegmenter(
    lexicon: Map<String, TokenKind> = emptyMap(),
) {
    private val dict: Map<String, TokenKind> = lexicon
    private val maxDictLen: Int = dict.keys.maxOfOrNull { it.length } ?: 0

    /**
     * 对 [text] 分词；空输入返回空列表。返回列表与原文逐字对齐：相邻 Token 的
     * `end == 下一 Token.start`，首尾分别落在 0 与 `text.length`。
     */
    fun tokenize(text: CharSequence): List<Token> {
        if (text.isEmpty()) return emptyList()
        val out = ArrayList<Token>()
        var i = 0
        val n = text.length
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
                    val dictHit = matchDictLongest(text, i, n)
                    if (dictHit != null) {
                        out.add(dictHit)
                        i = dictHit.end
                    } else {
                        out.add(Token(c.toString(), i, i + 1, TokenKind.OTHER))
                        i++
                    }
                }
                isAsciiAlnum(c) -> {
                    var j = i
                    while (j < n && isAsciiAlnum(text[j])) j++
                    val run = text.substring(i, j)
                    out.add(Token(run, i, j, dict[run] ?: TokenKind.OTHER))
                    i = j
                }
                else -> {
                    var j = i
                    while (j < n && !isCjk(text[j]) && !isAsciiAlnum(text[j])) j++
                    out.add(Token(text.substring(i, j), i, j, TokenKind.OTHER))
                    i = j
                }
            }
        }
        return out
    }

    /** 词典正向最大匹配：从 [i] 起取词典内最长前缀；未命中返回 null。 */
    private fun matchDictLongest(text: CharSequence, i: Int, n: Int): Token? {
        if (maxDictLen == 0) return null
        var len = minOf(maxDictLen, n - i)
        while (len >= 1) {
            val sub = text.subSequence(i, i + len).toString()
            dict[sub]?.let { return Token(sub, i, i + len, it) }
            len--
        }
        return null
    }

    /**
     * TIME 规则：`YYYY年[M月][D日]` 或 `HH:MM(:SS)?`。只认 ASCII 数字；
     * 格式不完整（如只有数字没有年 / 冒号）返回 null，交上层类别归并。
     */
    private fun matchTime(text: CharSequence, i: Int, n: Int): Token? {
        val digitsEnd = consumeDigits(text, i, n)
        if (digitsEnd == i) return null

        // 日期：数字 + 年，月 / 日两段可选。
        if (digitsEnd < n && text[digitsEnd] == '年') {
            var j = digitsEnd + 1
            val monthEnd = consumeDigits(text, j, n)
            if (monthEnd > j && monthEnd < n && text[monthEnd] == '月') {
                j = monthEnd + 1
                val dayEnd = consumeDigits(text, j, n)
                if (dayEnd > j && dayEnd < n && text[dayEnd] == '日') j = dayEnd + 1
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
    private fun consumeDigits(text: CharSequence, i: Int, n: Int): Int {
        var j = i
        while (j < n && text[j] in '0'..'9') j++
        return j
    }

    /** CJK 统一表意文字（基本区 + 扩展 A + 兼容表意文字）；不含中文标点。 */
    private fun isCjk(c: Char): Boolean =
        c.code in 0x4E00..0x9FFF || c.code in 0x3400..0x4DBF || c.code in 0xF900..0xFAFF

    /** ASCII 字母与数字；刻意不用 Char.isLetter，避免把 CJK 汉字吞进拉丁串。 */
    private fun isAsciiAlnum(c: Char): Boolean =
        c in '0'..'9' || c in 'a'..'z' || c in 'A'..'Z'
}
