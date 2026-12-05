package io.legado.app.core.a2.nparse2

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * 数字解析辅助件：后缀量级表、区间分隔符表、安全落 Long、区间切分。
 *
 * 为什么字典单独成件：核心件只编排回执；后缀与分隔符是可扩展字典，
 * 后续加「千 / B / T」只动本表，不动解析与三态口径。
 */
object NparseRules2 {

    /** 后缀 → 量级；匹配时长词优先（亿先于万）。 */
    val SUFFIXES: List<Pair<String, Long>> = listOf(
        "亿" to 100_000_000L,
        "万" to 10_000L,
        "M" to 1_000_000L,
        "k" to 1_000L,
        "K" to 1_000L,
    )

    /** 区间分隔符：全角波浪 / 半角波浪 / 短横 / 长横 / 中文连词。 */
    val SEPARATORS: List<String> = listOf("～", "~", "–", "—", "到", "至", "-")

    /** 尾部后缀匹配；命中返 后缀串 to 量级，否则 null。 */
    fun matchSuffix(body: String): Pair<String, Long>? {
        for ((suffix, scale) in SUFFIXES) {
            if (body.endsWith(suffix)) return suffix to scale
        }
        return null
    }

    /** BigDecimal 安全落 Long；越界返 null，交核心件标溢出非法。 */
    fun toLong(value: BigDecimal): Long? {
        val max = BigDecimal.valueOf(Long.MAX_VALUE)
        val min = BigDecimal.valueOf(Long.MIN_VALUE)
        if (value > max || value < min) return null
        return value.setScale(0, RoundingMode.HALF_UP).longValueExact()
    }

    /**
     * 区间切分：分隔符恰好一个才返回左右两段；缺失、重复或落在 0 位均返 null。
     */
    fun splitRange(text: String): Pair<String, String>? {
        var bestIdx = -1
        var bestSep = ""
        for (sep in SEPARATORS) {
            val idx = text.indexOf(sep)
            if (idx > 0 && (bestIdx == -1 || idx < bestIdx)) {
                bestIdx = idx
                bestSep = sep
            }
        }
        if (bestIdx < 0) return null
        val left = text.substring(0, bestIdx).trim()
        val right = text.substring(bestIdx + bestSep.length).trim()
        // 两段内不得再含任何分隔符（含同符重复）。
        if (left.contains(bestSep) || right.contains(bestSep)) return null
        for (sep in SEPARATORS) {
            if (sep != bestSep && (left.contains(sep) || right.contains(sep))) return null
        }
        return left to right
    }
}
