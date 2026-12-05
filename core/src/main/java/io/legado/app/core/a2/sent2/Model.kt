package io.legado.app.core.a2.sent2

/**
 * 句子切分内核（sent2）辅助件：三态标记、句切片与切分回执。
 *
 * 为什么三态用枚举不散字符串：上层画像要按 PLAIN / ASSUMED / CLAMPED / INVALID
 * 分流计数，字符串散点会让文案漂移直接吃掉一整路计数；枚举在编译期兜底检查。
 * 本包自声明，不跨包引用，不 import 既有 a2 任何包。
 */
enum class SentMark2 {

    /** 全部句子均由句末标点收口，无推定、钳制、非法情形。 */
    PLAIN,

    /** 兜底推定态：句子在段落边界 / 文末收口，但句内未出现句末标点，按边界推定收口。 */
    ASSUMED,

    /** 越界钳制态：产出句数超出安全上限，尾部句子被钳制丢弃，只保留前 maxSentences 句。 */
    CLAMPED,

    /** 非法输入态：源串为空或纯空白，本轮不产出可用句列。 */
    INVALID,
}

/**
 * 单句切片（不可变）。
 *
 * @param ordinal 句序（0 起，按原文顺序）
 * @param text 原文 [start, end) 半开区间直摘，不补字、不丢字
 * @param start 起始下标（含），回源到原串
 * @param endExclusive 结束下标（不含），回源到原串
 * @param closedByTerminal 本句是否由句末标点收口；false 表示靠段落边界 / 文末推定收口
 * @param absorbedClosingQuote 句末标点后紧跟的收尾引号 / 括号是否并入本句（不丢到下一句）
 */
data class Sentence2(
    val ordinal: Int,
    val text: String,
    val start: Int,
    val endExclusive: Int,
    val closedByTerminal: Boolean,
    val absorbedClosingQuote: Boolean,
) {
    /** 句长：按切片区间计，与 text 字符数一致。 */
    val length: Int get() = endExclusive - start
}

/**
 * 一趟句子切分回执（不可变）。
 *
 * @param sentences 句列，顺序与原文逐字对齐；非法回执为空表
 * @param mark 回执总态：INVALID > CLAMPED > ASSUMED > PLAIN
 * @param paragraphBreaks 强制句界的段落换行（\n）个数
 * @param closingQuoteCount 被并入句尾的收尾引号 / 括号条数
 * @param ellipsisCount 识别出的省略号个数（…… / … / 连续三点及以上）
 * @param abbrevDotCount 未被当作句末断点的缩写点 / 小数点个数
 */
data class SentReport2(
    val sentences: List<Sentence2>,
    val mark: SentMark2,
    val paragraphBreaks: Int,
    val closingQuoteCount: Int,
    val ellipsisCount: Int,
    val abbrevDotCount: Int,
)
