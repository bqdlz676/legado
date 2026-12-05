package io.legado.app.core.a2.sci2

import java.lang.Double as JdkDouble
import java.math.BigDecimal

/**
 * 科学计数法核心件：`d.dddE±n` 解析、规范形生成、有效位舍入、极值夹取。
 *
 * 口径：大小写不敏感的指数标记；小写 `e` / 首尾空白 / 裸十进制按推定接受并留痕；
 * 解析值超出 Double 有限范围钳制到 ±MAX_VALUE 并标 CLAMPED；空串、非法字符、
 * 指数段残缺、非有限字面量判 INVALID；负零在 [SciOut2.sign] 上保留 -1，与正零区分。
 *
 * 纯函数 + 不可变回执：无 IO、无线程、无可变全局；生成结果必须能被 [parse] 解析回原值。
 */
object SciCore2 {

    /** 解析科学计数串；[sigDigits] 为 0 表示不做有效位定标，>0 时按该有效位舍入尾数。 */
    fun parse(text: String, sigDigits: Int = 0): SciOut2 {
        if (text.isBlank()) {
            return invalid(text, SciIssueKind2.EMPTY, -1, "空串或去空白后为空")
        }
        val trimmed = text.trim()
        val assumedWhitespace = trimmed != text

        val eIdx = trimmed.indexOfFirst { it == 'e' || it == 'E' }
        val mantPart: String
        val expPart: String?
        val lowerE: Boolean
        if (eIdx >= 0) {
            mantPart = trimmed.substring(0, eIdx)
            expPart = trimmed.substring(eIdx + 1)
            lowerE = trimmed[eIdx] == 'e'
        } else {
            mantPart = trimmed
            expPart = null
            lowerE = false
        }

        // 尾数形态校验：可选符号 + 数字 + 至多一个小数点。
        var i = 0
        if (mantPart.startsWith("+") || mantPart.startsWith("-")) i = 1
        var dotSeen = false
        var digitSeen = false
        while (i < mantPart.length) {
            val c = mantPart[i]
            when {
                c == '.' -> {
                    if (dotSeen) {
                        return invalid(text, SciIssueKind2.ILLEGAL_CHAR, offsetOf(text, trimmed, i), "小数点重复：$c")
                    }
                    dotSeen = true
                }
                c.isDigit() -> digitSeen = true
                else -> {
                    return invalid(text, SciIssueKind2.ILLEGAL_CHAR, offsetOf(text, trimmed, i), "尾数含非法字符：$c")
                }
            }
            i++
        }
        if (!digitSeen) {
            return invalid(text, SciIssueKind2.BAD_SHAPE, -1, "尾数缺数字")
        }

        var exponent = 0
        if (expPart != null) {
            if (expPart.isEmpty()) {
                return invalid(text, SciIssueKind2.BAD_EXPONENT, offsetOf(text, trimmed, eIdx + 1), "指数段残缺")
            }
            var j = 0
            if (expPart.startsWith("+") || expPart.startsWith("-")) j = 1
            var expDigit = false
            while (j < expPart.length) {
                val c = expPart[j]
                if (!c.isDigit()) {
                    return invalid(text, SciIssueKind2.BAD_EXPONENT, offsetOf(text, trimmed, eIdx + 1 + j), "指数段含非法字符：$c")
                }
                expDigit = true
                j++
            }
            if (!expDigit) {
                return invalid(text, SciIssueKind2.BAD_EXPONENT, offsetOf(text, trimmed, eIdx + 1), "指数缺数字")
            }
            val digitCount = expPart.length - if (expPart[0] in "+-") 1 else 0
            if (digitCount > SciRules2.EXP_DIGIT_LIMIT) {
                return invalid(text, SciIssueKind2.BAD_EXPONENT, offsetOf(text, trimmed, eIdx + 1), "指数位数超上限")
            }
            exponent = expPart.toInt()
        }

        val mantBd = try {
            BigDecimal(ensureLeadingZero(mantPart))
        } catch (e: NumberFormatException) {
            return invalid(text, SciIssueKind2.BAD_SHAPE, -1, "尾数无法解析")
        }
        val rounded = if (sigDigits in 1..SciRules2.MAX_SIGNIFICANT) {
            SciRules2.roundSignificant(mantBd, sigDigits)
        } else {
            mantBd
        }

        val safeExp = exponent.coerceIn(-999, 999)
        val value = rounded.multiply(SciRules2.tenPower(safeExp))
        val valueD = value.toDouble()

        val sign = when {
            rounded.signum() < 0 -> -1
            rounded.signum() > 0 -> 1
            else -> SciRules2.zeroSignOf(mantPart)
        }

        if (!valueD.isFinite()) {
            val clamped = if (sign < 0) -JdkDouble.MAX_VALUE else JdkDouble.MAX_VALUE
            return SciOut2(
                raw = text, mantissa = clamped, exponent = exponent, sign = sign,
                text = null, mark = SciMark2.CLAMPED,
                issue = SciIssue2(SciIssueKind2.OUT_OF_RANGE, -1, "超出 Double 有限范围，已钳制到 ±MAX_VALUE"),
            )
        }

        val (normMant, normExp) = SciRules2.normalize(value, if (sigDigits > 0) sigDigits else 0)
        val textOut = SciRules2.canonicalText(normMant, normExp, sign)
        val mantissaD = normMant.toDouble() * sign
        val assumed = assumedWhitespace || lowerE || expPart == null
        return SciOut2(
            raw = text, mantissa = mantissaD, exponent = normExp, sign = sign,
            text = textOut, mark = if (assumed) SciMark2.ASSUMED else SciMark2.PLAIN, issue = null,
        )
    }

    /** 由有限 Double 生成规范科学形；非有限值（NaN / Infinity）判 INVALID。 */
    fun format(value: Double, sigDigits: Int = 3): SciOut2 {
        if (value.isNaN() || value.isInfinite()) {
            return invalid(value.toString(), SciIssueKind2.NON_FINITE, -1, "非有限值 NaN/Infinity")
        }
        val sign = when {
            value < 0 -> -1
            value > 0 -> 1
            else -> {
                val rawBits = JdkDouble.doubleToRawLongBits(value)
                if (rawBits and (1L shl 63) != 0L) -1 else 1
            }
        }
        val bd = BigDecimal.valueOf(value)
        val (normMant, exp) = SciRules2.normalize(bd, sigDigits)
        val textOut = SciRules2.canonicalText(normMant, exp, sign)
        val mantissaD = normMant.toDouble() * sign
        return SciOut2(
            raw = value.toString(), mantissa = mantissaD, exponent = exp, sign = sign,
            text = textOut, mark = SciMark2.PLAIN, issue = null,
        )
    }

    /** 规范形判定：通过态（PLAIN / ASSUMED / CLAMPED）返 true，INVALID 返 false。 */
    fun isValid(text: String): Boolean = parse(text).mark != SciMark2.INVALID

    /** 尾数补整数位：`.5` → `0.5`，`-.5` → `-0.5`；其余原样返回。 */
    private fun ensureLeadingZero(mantPart: String): String {
        if (mantPart.startsWith(".")) return "0$mantPart"
        if (mantPart.startsWith("-.")) return "-0" + mantPart.substring(2)
        if (mantPart.startsWith("+.")) return "+0" + mantPart.substring(2)
        return mantPart
    }

    /** 原文下标回查：trimmed 内 0 基位置映射回原文 0 基下标。 */
    private fun offsetOf(raw: String, trimmed: String, trimmedIndex: Int): Int {
        val start = raw.indexOf(trimmed)
        return if (start < 0) -1 else start + trimmedIndex
    }

    private fun invalid(raw: String, kind: SciIssueKind2, at: Int, detail: String): SciOut2 =
        SciOut2(
            raw = raw, mantissa = null, exponent = null, sign = 0, text = null,
            mark = SciMark2.INVALID, issue = SciIssue2(kind, at, detail),
        )
}
