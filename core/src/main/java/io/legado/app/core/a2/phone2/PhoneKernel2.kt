package io.legado.app.core.a2.phone2

/**
 * 电话号码归一核心件：数字抽取 → 分机切出 → 国家码分隔 → 长度校验 → 尾号掩码。
 *
 * 口径：先按分机标记切出分机位；主体只留数字与格式分隔符，其余字符进非法留痕；
 * 总位数越出 15 上限先收口再校验；国家码按已知前缀表分隔，未识别前缀记推定；
 * 国内号短于 5 位判非法。回执不丢原串，失败原因只留痕不参与计算。
 */
object PhoneKernel2 {

    /**
     * 归一一个电话号码原文。
     * @param text 待归一号码串，可带空格 / 短横 / 括号 / 国家码前缀 / 分机标记
     */
    fun parse(text: String): PhoneOut2 {
        if (text.isBlank()) {
            return PhoneOut2(
                raw = text, countryCode = null, nationalNumber = null, extension = null,
                masked = null, illegalChars = emptyList(),
                mark = Phone2Mark2.INVALID, issue = "空串或去空白后为空",
            )
        }
        val trimmed = text.trim()
        val trimmedAssumed = trimmed != text

        val (body, extension) = PhoneDigits2.splitExtension(trimmed)
        val extract = PhoneDigits2.extract(body)

        var digits = extract.digits
        var clamped = false
        if (digits.length > PhoneDigits2.MAX_DIGITS) {
            digits = digits.substring(0, PhoneDigits2.MAX_DIGITS)
            clamped = true
        }

        if (digits.isEmpty()) {
            return PhoneOut2(
                raw = text, countryCode = null, nationalNumber = null, extension = extension,
                masked = null, illegalChars = extract.illegalChars,
                mark = Phone2Mark2.INVALID, issue = "无可识别数字位",
            )
        }
        if (extract.illegalChars.isNotEmpty()) {
            return PhoneOut2(
                raw = text, countryCode = null, nationalNumber = null, extension = extension,
                masked = null, illegalChars = extract.illegalChars,
                mark = Phone2Mark2.INVALID, issue = "含非法字母 / 符号",
            )
        }

        var countryCode: String? = null
        var national = digits
        var ccAssumed = false
        val start00 = digits.startsWith("00")
        if (extract.hadPlus || start00) {
            val after = if (start00) digits.substring(2) else digits
            val (hit, remain) = PhoneDigits2.splitCountry(after)
            countryCode = hit
            national = remain
            if (hit == null) ccAssumed = true
        }

        if (national.length < PhoneDigits2.MIN_NATIONAL_DIGITS) {
            return PhoneOut2(
                raw = text, countryCode = countryCode, nationalNumber = null, extension = extension,
                masked = null, illegalChars = emptyList(),
                mark = Phone2Mark2.INVALID, issue = "国内号长度不足",
            )
        }

        val masked = PhoneDigits2.mask(national)
        val mark = when {
            clamped -> Phone2Mark2.CLAMPED
            trimmedAssumed || start00 || ccAssumed -> Phone2Mark2.ASSUMED
            else -> Phone2Mark2.PLAIN
        }
        return PhoneOut2(text, countryCode, national, extension, masked, emptyList(), mark, null)
    }
}
