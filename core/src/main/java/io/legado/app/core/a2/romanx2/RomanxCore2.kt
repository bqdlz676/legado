package io.legado.app.core.a2.romanx2

/**
 * 罗马数字核心件：整数 → 罗马形、罗马形 → 整数、规范形校验。
 *
 * 口径：标准减法形（IV / IX / XL / XC / CD / CM）；范围 1..3999；
 * 解析先过字符表再过规范形正则，最后回查位值范围；生成结果必须能被 [parse]
 * 解析回原数，往返不一致说明贪心表错位，直接 check 拦下，不放行到上层。
 *
 * 纯函数 + 不可变回执：无 IO、无线程、无可变全局。
 */
object RomanxCore2 {

    /**
     * 整数转罗马数字。
     * @param n 页码（1 基）；≤0 判 INVALID；>3999 钳制到 3999 标 CLAMPED。
     */
    fun toRoman(n: Int): RomanxOut2 {
        if (n <= 0) {
            return RomanxOut2(
                raw = n.toString(), value = null, text = null,
                mark = RomanxMark2.INVALID,
                issue = RomanxIssue2(RomanxIssueKind2.ZERO_OR_NEG, -1, "入参 ≤0，罗马数字不从零起"),
            )
        }
        if (n > RomanxRules2.MAX) {
            val clamped = RomanxRules2.greedyBuild(RomanxRules2.MAX)
            return RomanxOut2(
                raw = n.toString(), value = RomanxRules2.MAX, text = clamped,
                mark = RomanxMark2.CLAMPED,
                issue = RomanxIssue2(
                    RomanxIssueKind2.OUT_OF_RANGE, -1,
                    "超出 ${RomanxRules2.MAX}，已钳制到 ${RomanxRules2.MAX}",
                ),
            )
        }
        val text = RomanxRules2.greedyBuild(n)
        // 往返断言：生成串必须解析回原数；失败说明贪心表拼错。
        check(parse(text).value == n) { "罗马数字往返解析失败：$n → $text" }
        return RomanxOut2(
            raw = n.toString(), value = n, text = text,
            mark = RomanxMark2.PLAIN, issue = null,
        )
    }

    /**
     * 解析罗马数字为整数；大小写不敏感，首尾空白推定剥离。
     * 非法字符 / 非规范减法形 / 越界值返 INVALID，value 为 null。
     */
    fun parse(text: String): RomanxOut2 {
        if (text.isBlank()) {
            return RomanxOut2(
                raw = text, value = null, text = null,
                mark = RomanxMark2.INVALID,
                issue = RomanxIssue2(RomanxIssueKind2.EMPTY, -1, "空串或去空白后为空"),
            )
        }
        val trimmed = text.trim()
        val assumedWhitespace = trimmed != text
        val upper = trimmed.uppercase()

        upper.forEachIndexed { i, ch ->
            if (RomanxRules2.charValue(ch) == null) {
                return RomanxOut2(
                    raw = text, value = null, text = null,
                    mark = RomanxMark2.INVALID,
                    issue = RomanxIssue2(
                        RomanxIssueKind2.ILLEGAL_CHAR, offsetOf(text, trimmed, i),
                        "含 I V X L C D M 以外字符：$ch",
                    ),
                )
            }
        }

        if (!RomanxRules2.CANONICAL.matches(upper)) {
            return RomanxOut2(
                raw = text, value = null, text = null,
                mark = RomanxMark2.INVALID,
                issue = RomanxIssue2(
                    RomanxIssueKind2.BAD_SUBTRACT, -1,
                    "非经典减法形写法（连写超三次 / V L D 重复 / 非法减位组合）",
                ),
            )
        }

        val value = RomanxRules2.accumulate(upper)
        if (value < RomanxRules2.MIN || value > RomanxRules2.MAX) {
            return RomanxOut2(
                raw = text, value = null, text = null,
                mark = RomanxMark2.INVALID,
                issue = RomanxIssue2(
                    RomanxIssueKind2.OUT_OF_RANGE, -1,
                    "解析值 $value 不在 ${RomanxRules2.MIN}..${RomanxRules2.MAX}",
                ),
            )
        }

        val assumedCase = trimmed.any { it.isLowerCase() }
        val mark = when {
            assumedWhitespace || assumedCase -> RomanxMark2.ASSUMED
            else -> RomanxMark2.PLAIN
        }
        return RomanxOut2(
            raw = text, value = value, text = upper,
            mark = mark, issue = null,
        )
    }

    /** 规范形判定：通过态（PLAIN / ASSUMED / CLAMPED）返 true，INVALID 返 false。 */
    fun isValid(text: String): Boolean = parse(text).mark != RomanxMark2.INVALID

    /** 原文下标回查：trimmed 内 0 基位置映射回原文 0 基下标。 */
    private fun offsetOf(raw: String, trimmed: String, trimmedIndex: Int): Int {
        val start = raw.indexOf(trimmed)
        return if (start < 0) -1 else start + trimmedIndex
    }
}
