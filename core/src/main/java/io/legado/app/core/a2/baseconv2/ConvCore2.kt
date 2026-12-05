package io.legado.app.core.a2.baseconv2

import java.math.BigInteger

/**
 * 进制互转内核：2..36 任意进制互转，纯函数无 IO 无线程。
 *
 * 口径：
 * - 大数一律走 [BigInteger]，不经过 Long 中间值，避免长整型溢出。
 * - 源串可带单个前导 `-` / `+` 符号；解析前逐数码校验，非法数码留下标。
 * - 前导零默认剥离并记 [ConvMark2.ASSUMED]；[keepLeadingZeros] 为真时按源串位宽补零对齐。
 * - 进制越出 2..36 夹取到边界进制，记 [ConvMark2.CLAMPED]。
 */
object ConvCore2 {

    /**
     * 进制互转主入口。
     *
     * @param source 源串；可带单个前导符号
     * @param fromRadix 源进制；越界夹取到 2 或 36
     * @param toRadix 目标进制；越界夹取到 2 或 36
     * @param keepLeadingZeros 保留口径：结果按源串位宽补前导零；默认剥离
     */
    fun convert(
        source: String,
        fromRadix: Int,
        toRadix: Int,
        keepLeadingZeros: Boolean = false,
    ): ConvOut2 {
        if (source.isEmpty()) {
            return ConvOut2(source, fromRadix, toRadix, null, -1, ConvMark2.INVALID, "空源串")
        }
        var fr = fromRadix
        var tr = toRadix
        var mark = ConvMark2.PLAIN
        var issue: String? = null
        if (!isValidRadix(fromRadix)) {
            fr = clampRadix(fromRadix)
            mark = ConvMark2.CLAMPED
            issue = "fromRadix 越界夹取到 $fr"
        }
        if (!isValidRadix(toRadix)) {
            tr = clampRadix(toRadix)
            mark = ConvMark2.CLAMPED
            issue = (issue ?: "") + " toRadix 越界夹取到 $tr"
        }
        var start = 0
        var negative = false
        if (source[0] == '-' || source[0] == '+') {
            negative = source[0] == '-'
            start = 1
        }
        if (start == source.length) {
            return ConvOut2(source, fr, tr, null, -1, ConvMark2.INVALID, "仅符号位无可解析数码")
        }
        var i = start
        var leadingZeros = 0
        while (i < source.length && source[i] == '0') {
            leadingZeros++
            i++
        }
        val rest = source.substring(i)
        for (j in rest.indices) {
            val v = digitValue(rest[j])
            if (v < 0 || v >= fr) {
                val idx = i + j
                return ConvOut2(source, fr, tr, null, idx, ConvMark2.INVALID, "非法数码或数码超进制：下标 $idx")
            }
        }
        val magnitude = if (rest.isEmpty()) BigInteger.ZERO else BigInteger(rest, fr)
        var body = magnitude.toString(tr).uppercase()
        if (magnitude == BigInteger.ZERO) body = "0"
        val sourceLen = source.length - start
        if (keepLeadingZeros && magnitude != BigInteger.ZERO && leadingZeros > 0 && body.length < sourceLen) {
            body = "0".repeat(sourceLen - body.length) + body
        }
        val result = if (negative && magnitude != BigInteger.ZERO) "-$body" else body
        if (leadingZeros > 0 && mark == ConvMark2.PLAIN) {
            mark = ConvMark2.ASSUMED
            issue = "前导零 $leadingZeros 位已剥离"
        }
        return ConvOut2(source, fr, tr, result, -1, mark, issue)
    }
}
