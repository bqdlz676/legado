package io.legado.app.core.a2.pagenum2

/**
 * 页码识别核心件：五形态识别、单调性校验、跳号 / 回落留痕、页眉页脚剥离。
 *
 * 五形态口径：第N页 / - N - / N/M / 罗马页码 / 中文数字页；形态判定按上面顺序
 * 回退，数值解析走 [PageNumRules2.parseNumber]。序列口径：页码应非降序且逐页 +1，
 * 同值记重复，向上跳号入 skips，向下回落入 drops；识别不出的行留在正文。
 *
 * 本件为纯内存扫描：无 IO、无线程、无可变全局；同一入参两次扫描逐字相同。
 */
object PageNumCore2 {

    /**
     * 识别单行页码。
     * @param line 原始行文本
     */
    fun recognize(line: String): PageNumOut2 {
        if (line.isBlank()) {
            return invalid(line, PageIssueKind2.EMPTY, -1, "空行或去空白后为空")
        }
        val trimmed = line.trim()
        val assumedWhitespace = trimmed != line

        // 1. 第N页
        if (trimmed.startsWith("第") && trimmed.endsWith("页") && trimmed.length >= 3) {
            val middle = trimmed.substring(1, trimmed.length - 1).trim()
            val value = PageNumRules2.parseNumber(middle)
            return finish(line, middle, value, null, PageForm2.DI_JIE, assumedWhitespace)
        }

        // 2. - N -
        if (trimmed.startsWith("-") && trimmed.endsWith("-") && trimmed.length >= 3) {
            val middle = trimmed.substring(1, trimmed.length - 1).trim()
            val value = PageNumRules2.parseNumber(middle)
            return finish(line, middle, value, null, PageForm2.DASHED, assumedWhitespace)
        }

        // 3. N/M
        val slash = trimmed.indexOf('/')
        if (slash in 1 until trimmed.length - 1) {
            val left = trimmed.substring(0, slash).trim()
            val right = trimmed.substring(slash + 1).trim()
            val leftValue = PageNumRules2.parseNumber(left)
            val rightValue = PageNumRules2.parseNumber(right)
            if (leftValue == null || rightValue == null) {
                return invalid(line, PageIssueKind2.ILLEGAL_CHAR, slash, "分数两侧数值无法解析")
            }
            if (leftValue > rightValue) {
                return invalid(line, PageIssueKind2.BAD_PAIR, slash, "分子 $leftValue 大于分母 $rightValue")
            }
            return finish(line, left, leftValue, rightValue, PageForm2.FRACTION, assumedWhitespace)
        }

        // 4. 罗马页码
        if (trimmed.isNotEmpty() && trimmed.all { PageNumRules2.isRomanChar(it) }) {
            val value = PageNumRules2.parseRoman(trimmed)
            return finish(line, trimmed, value, null, PageForm2.ROMAN, assumedWhitespace)
        }

        // 5. 中文数字页
        if (trimmed.isNotEmpty() && trimmed.all { PageNumRules2.isHanChar(it) }) {
            val value = PageNumRules2.parseHan(trimmed)
            return finish(line, trimmed, value, null, PageForm2.HAN, assumedWhitespace)
        }

        return invalid(line, PageIssueKind2.NOT_PAGE_LINE, -1, "五种页码形态均不匹配")
    }

    /**
     * 剥离页眉页脚页码行并做序列单调性校验。
     * @param lines 原始多行文本
     */
    fun splitBlock(lines: List<String>): PageBlock2 {
        val body = mutableListOf<String>()
        val pageLines = mutableListOf<StripLine2>()
        val entries = mutableListOf<SeqEntry2>()

        lines.forEachIndexed { idx, line ->
            val out = recognize(line)
            val lineNo = idx + 1
            if (out.value != null) {
                pageLines.add(StripLine2(lineNo, line, out))
                entries.add(SeqEntry2(lineNo, out))
            } else {
                body.add(line)
            }
        }

        var prev: Int? = null
        var repeatCount = 0
        val skips = mutableListOf<Jump2>()
        val drops = mutableListOf<Jump2>()

        entries.forEach { entry ->
            val value = entry.out.value!!
            val p = prev
            when {
                p == null -> Unit
                value == p -> repeatCount++
                value > p -> if (value > p + 1) {
                    skips.add(Jump2(p, value, entry.line, "跳号：$p → $value"))
                }
                else -> drops.add(Jump2(p, value, entry.line, "回落：$p → $value"))
            }
            prev = value
        }

        return PageBlock2(
            body = body,
            pageLines = pageLines,
            entries = entries,
            skips = skips,
            drops = drops,
            repeatCount = repeatCount,
        )
    }

    /** 按解析结果组帧：界内放行 / 越上界钳制 / 非法留痕。 */
    private fun finish(
        raw: String,
        numberText: String,
        value: Int?,
        total: Int?,
        form: PageForm2,
        assumedWhitespace: Boolean,
    ): PageNumOut2 {
        if (value == null) {
            return invalid(raw, PageIssueKind2.ILLEGAL_CHAR, -1, "数值无法解析：$numberText")
        }
        if (value < 1) {
            return invalid(raw, PageIssueKind2.BAD_RANGE, -1, "页码值 $value ≤ 0")
        }
        if (value > PageNumRules2.MAX) {
            val issue = PageIssue2(
                PageIssueKind2.BAD_RANGE, -1, -1,
                "页码值 $value 超出 ${PageNumRules2.MAX}，已钳制",
            )
            return PageNumOut2(
                raw = raw, value = PageNumRules2.MAX, total = total,
                form = form, mark = PageNumMark2.CLAMPED, issue = issue,
            )
        }
        val assumedCase = PageNumRules2.hasLowerRoman(numberText)
        val assumedFullwidth = PageNumRules2.hasFullwidthDigit(numberText)
        val mark = when {
            assumedWhitespace || assumedCase || assumedFullwidth -> PageNumMark2.ASSUMED
            else -> PageNumMark2.PLAIN
        }
        return PageNumOut2(
            raw = raw, value = value, total = total,
            form = form, mark = mark, issue = null,
        )
    }

    private fun invalid(raw: String, kind: PageIssueKind2, at: Int, detail: String): PageNumOut2 =
        PageNumOut2(
            raw = raw, value = null, total = null,
            form = PageForm2.NONE, mark = PageNumMark2.INVALID,
            issue = PageIssue2(kind, -1, at, detail),
        )
}
