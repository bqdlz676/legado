package io.legado.app.core.a2.number2

/**
 * 中文数字与量词解析内核：简繁大小写数字、章节序号、量词区间、非法输入标注。
 *
 * 为什么纯解析不做归一改写：上层排序、区间校验只需要数值与体例；把「十四」改成
 * 「14」属于展示层职责，本层不越界。解析失败统一给 null + INVALID，不留 0 兜底
 * （0 是合法值，拿失败当 0 会污染区间比较）。
 */
object ChineseNumeral {

    /** 中文小写数字。 */
    private val LOWER_DIGIT = mapOf(
        '零' to 0L, '一' to 1L, '二' to 2L, '三' to 3L, '四' to 4L,
        '五' to 5L, '六' to 6L, '七' to 7L, '八' to 8L, '九' to 9L, '两' to 2L,
    )

    /** 大写金额数字。 */
    private val UPPER_DIGIT = mapOf(
        '壹' to 1L, '贰' to 2L, '叁' to 3L, '肆' to 4L, '伍' to 5L,
        '陆' to 6L, '柒' to 7L, '捌' to 8L, '玖' to 9L,
    )

    /** 十位 / 百位 / 千位单位。 */
    private val SMALL_UNIT = mapOf(
        '十' to 10L, '拾' to 10L, '百' to 100L, '佰' to 100L,
        '千' to 1000L, '仟' to 1000L,
    )

    /** 万 / 亿级单位（含繁体）。 */
    private val BIG_UNIT = mapOf(
        '万' to 10000L, '萬' to 10000L,
        '亿' to 100000000L, '億' to 100000000L,
    )

    /** 可挂在数字尾部的量词字。 */
    private val UNIT_CHARS = setOf(
        '章', '回', '节', '卷', '部', '集', '篇', '个', '岁', '年',
        '级', '周', '月', '本', '条', '件', '人', '位', '次', '名',
    )

    /** 章节序号正则：可选「第」+ 序号 + 章节类字。 */
    private val ORDINAL_RE = Regex("^第?\\s*([0-9零一二三四五六七八九十百千万两壹贰叁肆伍陆柒捌玖拾佰仟萬億]+)\\s*([章回节卷部])")

    /** 区间分隔符。 */
    private val RANGE_SEPARATOR_RE = Regex("至|到|～|~|—|–|-")

    /** 阿拉伯数字串。 */
    private val DIGIT_RE = Regex("^[0-9]+$")

    /**
     * 解析单个数字（可带尾部量词）。
     */
    fun parse(text: String): NumberParse2 {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return NumberParse2(text, null, NumeralCase2.UNKNOWN, null, Mark2.INVALID)
        }

        var core = trimmed
        var unit: String? = null
        val last = trimmed.last()
        if (last in UNIT_CHARS) {
            unit = last.toString()
            core = trimmed.substring(0, trimmed.length - 1)
        }

        val case = detectCase(core)
        val value = when {
            DIGIT_RE.matches(core) -> core.toLongOrNull()
            else -> parseChinese(core)
        }

        if (value == null) {
            return NumberParse2(text, null, case, unit, Mark2.INVALID)
        }
        return NumberParse2(text, value, case, unit, Mark2.PLAIN)
    }

    /**
     * 解析章节序号：必须以序号 + 章节类字收尾；缺「第」字记推定态。
     */
    fun chapterOrdinal(text: String): NumberParse2 {
        val trimmed = text.trim()
        val match = ORDINAL_RE.find(trimmed) ?: run {
            return NumberParse2(text, null, NumeralCase2.UNKNOWN, null, Mark2.INVALID)
        }
        val core = match.groupValues[1]
        val unit = match.groupValues[2]
        val value = when {
            DIGIT_RE.matches(core) -> core.toLongOrNull()
            else -> parseChinese(core)
        }
        if (value == null) {
            return NumberParse2(text, null, detectCase(core), unit, Mark2.INVALID)
        }
        val assumed = !trimmed.startsWith("第")
        return NumberParse2(
            raw = text,
            value = value,
            numeralCase = detectCase(core),
            unit = unit,
            mark = if (assumed) Mark2.ASSUMED else Mark2.PLAIN,
        )
    }

    /**
     * 解析量词区间：支持「三到五」「1-10」「二十至三十」；单值区间上下界相等。
     */
    fun parseRange(text: String): NumberRange2 {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            return NumberRange2(text, null, null, Mark2.INVALID, invalid = true)
        }

        val separator = RANGE_SEPARATOR_RE.find(trimmed)
        if (separator == null) {
            val single = parse(trimmed)
            return NumberRange2(
                raw = text,
                low = single.value,
                high = single.value,
                mark = single.mark,
                invalid = single.value == null,
            )
        }

        val lowStr = trimmed.substring(0, separator.range.start).trim()
        val highStr = trimmed.substring(separator.range.last + 1).trim()
        // 出现第二个分隔符视为结构非法，避免「1-3-5」被静默截成 1-3。
        if (RANGE_SEPARATOR_RE.containsMatchIn(highStr)) {
            return NumberRange2(text, null, null, Mark2.INVALID, invalid = true)
        }

        val low = parse(lowStr).value
        val high = parse(highStr).value
        if (low == null || high == null) {
            return NumberRange2(text, low, high, Mark2.INVALID, invalid = true)
        }
        if (low > high) {
            return NumberRange2(text, low, high, Mark2.CLAMPED, invalid = true)
        }
        return NumberRange2(text, low, high, Mark2.PLAIN, invalid = false)
    }

    /** 识别书写体例；纯符号 / 空串归 UNKNOWN。 */
    private fun detectCase(core: String): NumeralCase2 = when {
        DIGIT_RE.matches(core) -> NumeralCase2.DIGIT
        core.any { it == '萬' || it == '億' } -> NumeralCase2.TRADITIONAL
        core.any { it in UPPER_DIGIT || it == '拾' || it == '佰' || it == '仟' } -> NumeralCase2.UPPER
        core.any { it in LOWER_DIGIT || it in SMALL_UNIT || it == '万' || it == '亿' } -> NumeralCase2.LOWER
        else -> NumeralCase2.UNKNOWN
    }

    /**
     * 中文数字转 Long；支持 0-999999999 常用区间，遇非法字符返回 null。
     *
     * 累加口径：小单位（十百千）进当前段，万 / 亿级单位把当前段并入总数再清零。
     */
    private fun parseChinese(s: String): Long? {
        if (s.isEmpty()) return null
        var total = 0L
        var group = 0L
        var num = 0L
        for (c in s) {
            when {
                LOWER_DIGIT[c] != null -> num = LOWER_DIGIT[c]!!
                UPPER_DIGIT[c] != null -> num = UPPER_DIGIT[c]!!
                SMALL_UNIT[c] != null -> {
                    group += (if (num == 0L) 1L else num) * SMALL_UNIT[c]!!
                    num = 0
                }
                BIG_UNIT[c] != null -> {
                    total += (group + num) * BIG_UNIT[c]!!
                    group = 0
                    num = 0
                }
                else -> return null
            }
        }
        return total + group + num
    }
}
