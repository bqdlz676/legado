package io.legado.app.core.search.index

/**
 * 检索分词纯函数（纯 JVM，不依赖任何分词库、词典或网络）。
 *
 * 〔为什么中文用「相邻二字滑窗 + 单字」〕
 * 中文没有空格分词边界，又不允许引入第三方分词器：单字召回太宽（「风」会命中全书），
 * 整词切分又缺词典会漏召回。二字滑窗把任意相邻两字合成一个候选词项——「松风入耳」
 * 产出「松风 / 风入 / 入耳」，命中常见双字词；再保留单字兜底召回生僻字与单字词。
 * 代价是索引项变多，收益是零词典依赖下召回不丢；打分层再靠词频与短语命中把宽召回
 * 的噪声压下去。
 *
 * 〔分词口径，按序执行〕
 * 1. 全角 ASCII（U+FF01..U+FF5E）折半角，全角空格 U+3000 折普通空格；
 * 2. 大小写折叠为小写（Unicode 简单小写映射，结果确定，不走区域性规则）；
 * 3. 连续中文段：先收全部单字，再按相邻二字滑窗收 bigram；
 * 4. 连续英文 / 数字段：整段成一个词项；
 * 5. 标点、空白及其余不归类字符：切分并丢弃，不进索引；
 * 6. 空串 / 纯标点输入返回空表，不产空词项。
 *
 * 〔确定性〕同一输入两次调用逐项一致；归一化是逐字符映射，长度不变，原文与归一化串
 * 的字符下标一一对应，结果层可据此把高亮区间从归一化坐标映射回原文。
 */
object Tokenizer {

    /** 全角 ASCII 码位与半角的差值；全角字符码位减去本偏移即对应半角。 */
    private const val FULLWIDTH_OFFSET: Int = 0xFEE0

    /** 全角空格码位；半角为普通空格，单独归并。 */
    private const val FULLWIDTH_SPACE: Char = '　'

    /** 全角 ASCII 区间起点。 */
    private const val FULLWIDTH_LOW: Int = 0xFF01

    /** 全角 ASCII 区间终点。 */
    private const val FULLWIDTH_HIGH: Int = 0xFF5E

    /** 中文基本区起始码位。 */
    private const val CJK_BASE_LOW: Int = 0x4E00

    /** 中文基本区终点。 */
    private const val CJK_BASE_HIGH: Int = 0x9FFF

    /** 中文扩展 A 区起始码位，收生僻字。 */
    private const val CJK_EXT_LOW: Int = 0x3400

    /** 中文扩展 A 区终点。 */
    private const val CJK_EXT_HIGH: Int = 0x4DBF

    /**
     * 字符级归一化：全角折半角、小写化。逐字符映射、长度不变，供索引键与查询键共用，
     * 保证「ＡＢＣ」与「abc」落同一键。
     */
    fun normalize(raw: String): String {
        val sb = StringBuilder(raw.length)
        for (ch in raw) {
            val folded = when {
                ch == FULLWIDTH_SPACE -> ' '
                ch.code in FULLWIDTH_LOW..FULLWIDTH_HIGH -> Char(ch.code - FULLWIDTH_OFFSET)
                else -> ch
            }
            sb.append(folded.lowercaseChar())
        }
        return sb.toString()
    }

    /**
     * 把正文切成可索引词项；词项已归一化。返回顺序为扫描顺序，去重；调用方不依赖顺序，
     * 排序由倒排表与打分层各自保证。
     */
    fun tokenize(text: String): List<String> {
        val normalized = normalize(text)
        val tokens = LinkedHashSet<String>()
        var i = 0
        val n = normalized.length
        while (i < n) {
            val ch = normalized[i]
            when {
                isCjk(ch) -> {
                    var j = i
                    while (j < n && isCjk(normalized[j])) j++
                    // 单字兜底召回
                    for (k in i until j) tokens.add(normalized[k].toString())
                    // 相邻二字滑窗
                    for (k in i until j - 1) tokens.add(normalized.substring(k, k + 2))
                    i = j
                }
                isAsciiAlnum(ch) -> {
                    var j = i
                    while (j < n && isAsciiAlnum(normalized[j])) j++
                    tokens.add(normalized.substring(i, j))
                    i = j
                }
                else -> i++ // 标点、空白丢弃
            }
        }
        return tokens.toList()
    }

    /** 是否中文（基本区 + 扩展 A）；其余文字不按中文滑窗处理。 */
    private fun isCjk(ch: Char): Boolean =
        ch.code in CJK_BASE_LOW..CJK_BASE_HIGH || ch.code in CJK_EXT_LOW..CJK_EXT_HIGH

    /** 是否半角英文 / 数字；非半角字母数字不并入连续串，避免把中文段裹进英文词。 */
    private fun isAsciiAlnum(ch: Char): Boolean =
        ch.code < 128 && (ch.isLetterOrDigit())
}
