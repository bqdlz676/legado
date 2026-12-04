package io.legado.app.core.text.layout.wordcount

/**
 * 单段文本三套字数口径结果。
 *
 * 〔三套口径〕
 * 1. [rawCount]：所有字符数，含标点与空白，对应「总字数」。
 * 2. [bodyCount]：HAN + LATIN + DIGIT，不含标点空白，对应「正文字数」。
 * 3. [weighted]：阅读量口径——汉字计 1；连续拉丁字母并 1 词；连续数字并 1 数；
 *    标点、空白、其他字符计 0。
 *
 * @property empty 原文为空：三套数均 0。
 * @property assumedCount 落 [CharKind.OTHER] 的字符数；这些字符未被认定为汉字，只留痕。
 */
data class CountResult(
    val rawCount: Int,
    val bodyCount: Int,
    val weighted: Int,
    val empty: Boolean,
    val assumedCount: Int,
)

/**
 * 字数口径计算器：逐字符判定类别后再归并连续拉丁词 / 连续数字，不在字符级猜边界。
 *
 * 〔可拆分不变量〕先逐字符归类，再按「相邻同类并一段」归并；因此把同一串切成两半分别计数，
 * 两半加权之和 ≥ 整体加权（跨切口的连续段在整体里只并一次，拆开后各计一次）。
 */
object Count {

    /** 统计一段文本的三套字数；空文本三套均 0 并标 [CountResult.empty]。 */
    fun count(text: String): CountResult {
        if (text.isEmpty()) {
            return CountResult(rawCount = 0, bodyCount = 0, weighted = 0, empty = true, assumedCount = 0)
        }

        var body = 0
        var weighted = 0
        var assumed = 0
        var previous: CharKind? = null

        for (ch in text) {
            val kind = CharKind.of(ch)
            when (kind) {
                CharKind.HAN -> {
                    body += 1
                    weighted += 1
                }
                CharKind.LATIN -> {
                    body += 1
                    if (previous != CharKind.LATIN) weighted += 1
                }
                CharKind.DIGIT -> {
                    body += 1
                    if (previous != CharKind.DIGIT) weighted += 1
                }
                CharKind.OTHER -> assumed += 1
                CharKind.PUNCT, CharKind.SPACE -> Unit
            }
            previous = kind
        }

        return CountResult(
            rawCount = text.length,
            bodyCount = body,
            weighted = weighted,
            empty = false,
            assumedCount = assumed,
        )
    }
}
