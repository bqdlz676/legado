package io.legado.app.core.a2.charset

import kotlin.math.roundToInt

/**
 * 字节统计打分（纯 JVM 内核，零平台依赖、不引字符集解码器）。
 * 为什么只按「合法多字节序列覆盖率」打分：无 BOM 时只能靠字节模式猜编码；本件不做真实解码、
 * 不查表频，只统计有多少字节能被某套多字节规则吃成合法序列，覆盖率越高越像该编码。启发式
 * 口径，最终采信与否交 [Decide] 按阈值把关，本件只出候选排序与置信度。
 *
 * 三套规则：UTF-8 按 RFC 3629 字节构形；GBK / BIG5 按双字节 lead-trail 区间。ASCII 单字节
 * 在三套规则下都合法，区分度来自高字节；这是规则打分的固有边界，不在本件内伪装成解码结论。
 */
object Score {

    const val GBK: String = "GBK"
    const val BIG5: String = "BIG5"
    const val UTF8: String = "UTF-8"

    /**
     * 单个编码候选（不可变）。
     * @param encoding 规范编码名。
     * @param confidence 置信度 0..100，由覆盖率折算取整；越高越像。
     * @param coverage 合法序列字节占比 0..1，保留小数供复核置信度怎么来的。
     */
    data class Candidate(
        val encoding: String,
        val confidence: Int,
        val coverage: Double,
    )

    /**
     * 打分结果封闭两态：出齐候选 / 空样本兜底。互斥，禁 `null` 抹平。
     */
    sealed interface Outcome {

        /** 样本非空：候选按置信度降序、同分时按编码名升序排好。 */
        data class Scored(val candidates: List<Candidate>) : Outcome

        /** 样本为空：没有字节可统计，返回 UTF-8 兜底并留 noSample 痕，不猜覆盖率。 */
        data class NoSample(val reason: String) : Outcome
    }

    /**
     * 对样本字节打分。
     * @param bytes 文件字节样本；空数组直接落 [Outcome.NoSample]。
     */
    fun score(bytes: ByteArray): Outcome {
        if (bytes.isEmpty()) {
            return Outcome.NoSample("字节样本为 0，无可统计的多字节序列；按 UTF-8 兜底")
        }
        val candidates = listOf(
            candidate(UTF8, countUtf8(bytes), bytes.size),
            candidate(GBK, countGbk(bytes), bytes.size),
            candidate(BIG5, countBig5(bytes), bytes.size),
        ).sortedWith(compareByDescending<Candidate> { it.confidence }.thenBy { it.encoding })
        return Outcome.Scored(candidates)
    }

    private fun candidate(encoding: String, matched: Int, total: Int): Candidate {
        val coverage = matched.toDouble() / total.toDouble()
        val confidence = (coverage * 100.0).roundToInt().coerceIn(0, 100)
        return Candidate(encoding, confidence, coverage)
    }

    private fun continuation(b: Int): Boolean = b in 0x80..0xBF

    /** UTF-8 合法构形逐段吃掉字节；非法段只前进一字节，不计入命中。 */
    private fun countUtf8(bytes: ByteArray): Int {
        var matched = 0
        var i = 0
        val n = bytes.size
        while (i < n) {
            val b = bytes[i].toInt() and 0xFF
            when {
                b < 0x80 -> { matched++; i++ }
                b in 0xC2..0xDF && i + 1 < n && continuation(bytes[i + 1].toInt() and 0xFF) -> {
                    matched += 2; i += 2
                }
                b == 0xE0 && i + 2 < n && (bytes[i + 1].toInt() and 0xFF) in 0xA0..0xBF &&
                    continuation(bytes[i + 2].toInt() and 0xFF) -> { matched += 3; i += 3 }
                b in 0xE1..0xEC && i + 2 < n && continuation(bytes[i + 1].toInt() and 0xFF) &&
                    continuation(bytes[i + 2].toInt() and 0xFF) -> { matched += 3; i += 3 }
                b == 0xED && i + 2 < n && (bytes[i + 1].toInt() and 0xFF) in 0x80..0x9F &&
                    continuation(bytes[i + 2].toInt() and 0xFF) -> { matched += 3; i += 3 }
                (b == 0xEE || b == 0xEF) && i + 2 < n && continuation(bytes[i + 1].toInt() and 0xFF) &&
                    continuation(bytes[i + 2].toInt() and 0xFF) -> { matched += 3; i += 3 }
                b == 0xF0 && i + 3 < n && (bytes[i + 1].toInt() and 0xFF) in 0x90..0xBF &&
                    continuation(bytes[i + 2].toInt() and 0xFF) && continuation(bytes[i + 3].toInt() and 0xFF) -> {
                    matched += 4; i += 4
                }
                b in 0xF1..0xF3 && i + 3 < n && continuation(bytes[i + 1].toInt() and 0xFF) &&
                    continuation(bytes[i + 2].toInt() and 0xFF) && continuation(bytes[i + 3].toInt() and 0xFF) -> {
                    matched += 4; i += 4
                }
                b == 0xF4 && i + 3 < n && (bytes[i + 1].toInt() and 0xFF) in 0x80..0x8F &&
                    continuation(bytes[i + 2].toInt() and 0xFF) && continuation(bytes[i + 3].toInt() and 0xFF) -> {
                    matched += 4; i += 4
                }
                else -> i++
            }
        }
        return matched
    }

    /** GBK 双字节：lead 0x81..0xFE，trail 0x40..0xFE 但剔除 0x7F。 */
    private fun countGbk(bytes: ByteArray): Int {
        var matched = 0
        var i = 0
        val n = bytes.size
        while (i < n) {
            val b = bytes[i].toInt() and 0xFF
            if (b < 0x80) { matched++; i++; continue }
            val trail = if (i + 1 < n) bytes[i + 1].toInt() and 0xFF else -1
            if (b in 0x81..0xFE && trail in 0x40..0xFE && trail != 0x7F) { matched += 2; i += 2 } else i++
        }
        return matched
    }

    /** BIG5 双字节：lead 0xA4..0xF9，trail 0x40..0x7E 或 0xA1..0xFE。 */
    private fun countBig5(bytes: ByteArray): Int {
        var matched = 0
        var i = 0
        val n = bytes.size
        while (i < n) {
            val b = bytes[i].toInt() and 0xFF
            if (b < 0x80) { matched++; i++; continue }
            val trail = if (i + 1 < n) bytes[i + 1].toInt() and 0xFF else -1
            val trailOk = trail in 0x40..0x7E || trail in 0xA1..0xFE
            if (b in 0xA4..0xF9 && trailOk) { matched += 2; i += 2 } else i++
        }
        return matched
    }
}
