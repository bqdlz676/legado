package io.legado.app.core.a2.roman2

/**
 * 罗马数字核心件：整数 → 罗马形、罗马形 → 整数、规范形校验。
 *
 * 口径：标准减法形（IV / IX / XL / XC / CD / CM）；范围 1..3999；
 * 解析先过字符表再过规范形正则，最后回查位值范围；生成结果必须能被 [parse]
 * 解析回原数，往返不一致说明贪心表错位，直接 check 拦下，不放行到上层。
 */
object RomanCore2 {

    /**
     * 整数转罗马数字。
     * @param n 页码（1 基）；≤0 判 INVALID；>3999 钳制到 3999 标 CLAMPED。
     */
    fun toRoman(n: Int): RomanOut2 {
        if (n <= 0) {
            return RomanOut2(
                raw = n.toString(), value = null, text = null,
                mark = RomanMark2.INVALID,
                issue = RomanIssue2(RomanIssueKind2.ZERO_OR_NEG, -1, "入参 ≤0，罗马数字不从零起"),
            )
        }
        if (n > RomanRules2.MAX) {
            val clamped = RomanRules2.greedyBuild(RomanRules2.MAX)
            return RomanOut2(
                raw = n.toString(), value = RomanRules2.MAX, text = clamped,
                mark = RomanMark2.CLAMPED,
                issue = RomanIssue2(
                    RomanIssueKind2.OUT_OF_RANGE, -1,
                    "超出 ${RomanRules2.MAX}，已钳制到 ${RomanRules2.MAX}",
                ),
            )
        }
        val text = RomanRules2.greedyBuild(n)
        // 往返断言：生成串必须解析回原数；失败说明贪心表拼错。
        check(parse(text).value == n) { "罗马数字往返解析失败：$n → $text" }
        return RomanOut2(
            raw = n.toString(), value = n, text = text,
            mark = RomanMark2.PLAIN, issue = null,
        )
    }

    /**
     * 解析罗马数字为整数；大小写不敏感，首尾空白推定剥离。
     * 非法字符 / 非规范减法形 / 越界值返 INVALID，value 为 null。
     */
    fun parse(text: String): RomanOut2 {
        if (text.isBlank()) {
            return RomanOut2(
                raw = text, value = null, text = null,
                mark = RomanMark2.INVALID,
                issue = RomanIssue2(RomanIssueKind2.EMPTY, -1, "空串或去空白后为空"),
            )
        }
        val trimmed = text.trim()
        val assumedWhitespace = trimmed != text
        val upper = trimmed.uppercase()

        upper.forEachIndexed { i, ch ->
            if (RomanRules2.charValue(ch) == null) {
                return RomanOut2(
                    raw = text, value = null, text = null,
                    mark = RomanMark2.INVALID,
                    issue = RomanIssue2(
                        RomanIssueKind2.ILLEGAL_CHAR, i,
                        "含 I V X L C D M 以外字符：$ch",
                    ),
                )
            }
        }

        if (!RomanRules2.CANONICAL.matches(upper)) {
            return RomanOut2(
                raw = text, value = null, text = null,
                mark = RomanMark2.INVALID,
                issue = RomanIssue2(
                    RomanIssueKind2.BAD_SUBTRACT, -1,
                    "非经典减法形写法（连写超三次 / V L D 重复 / 非法减位组合）",
                ),
            )
        }

        val value = RomanRules2.accumulate(upper)
        if (value < RomanRules2.MIN || value > RomanRules2.MAX) {
            return RomanOut2(
                raw = text, value = null, text = null,
                mark = RomanMark2.INVALID,
                issue = RomanIssue2(
                    RomanIssueKind2.OUT_OF_RANGE, -1,
                    "解析值 $value 不在 ${RomanRules2.MIN}..${RomanRules2.MAX}",
                ),
            )
        }

        val assumedCase = trimmed.any { it.isLowerCase() }
        val mark = when {
            assumedWhitespace || assumedCase -> RomanMark2.ASSUMED
            else -> RomanMark2.PLAIN
        }
        return RomanOut2(
            raw = text, value = value, text = upper,
            mark = mark, issue = null,
        )
    }

    /** 规范形判定：通过态（PLAIN / ASSUMED / CLAMPED）返 true，INVALID 返 false。 */
    fun isValid(text: String): Boolean = parse(text).mark != RomanMark2.INVALID
}
