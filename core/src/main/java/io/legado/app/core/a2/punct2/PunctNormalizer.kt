package io.legado.app.core.a2.punct2

/**
 * 标点与空白规整内核：全半角归一、连续标点压缩、段首缩进标记剥离、不可见字符清理。
 *
 * 为什么流水线分四个可单测的私有步骤：每一步只改一类信号，计数各自留痕；对账时
 * 能分清一个标点是被归一、被压缩还是被剥离，而不是混成一个「清洗后字符串」。
 *
 * 纯计算：不读文件、不碰线程、不持全局可变状态。
 */
object PunctNormalizer {

    /** 半角 → 全角标点对照；只收中文排版常用成对 / 句读符号。 */
    private val HALF_TO_FULL = mapOf(
        ',' to '，',
        '.' to '。',
        '!' to '！',
        '?' to '？',
        ':' to '：',
        ';' to '；',
        '(' to '（',
        ')' to '）',
    )

    /** 参与叠用压缩的标点集合（含半角与全角）。 */
    private val PUNCT_CHARS = setOf(
        '，', '。', '！', '？', '：', '；', '（', '）', '、', '…', '—', '～',
        ',', '.', '!', '?', ':', ';', '(', ')',
    )

    /** 需清除的不可见字符：零宽符、软连字符、BOM、字联接符、NUL。 */
    private val INVISIBLE = setOf(
        '\u200B', '\u200C', '\u200D', '\uFEFF', '\u00AD', '\u2060', '\u0000',
    )

    /** 段首 / 段内空白字符集（换行单独保留为段落边界，不参与压缩）。 */
    private val SPACE_CHARS = setOf(' ', '\t', '\u3000', '\u00A0')

    /**
     * 规整入口。
     *
     * 步骤顺序：清不可见 → 剥段首缩进 → 半角归全角 → 压叠用标点 → 压段内空白。
     * 顺序不可颠倒：先清不可见字符，后续步骤计数才不被零宽符干扰。
     */
    fun normalize(text: String): PunctReport2 {
        if (text.isBlank()) {
            return PunctReport2(
                original = text,
                normalized = "",
                fullWidthConverted = 0,
                collapsedRuns = 0,
                leadingIndentStripped = 0,
                invisibleRemoved = 0,
                whitespaceCompressed = 0,
                mark = Mark2.INVALID,
                invalid = true,
            )
        }

        val (noInvisible, invisibleRemoved) = cleanInvisible(text)
        val (noIndent, leadingIndentStripped) = stripLeadingIndent(noInvisible)
        // 先压叠用再归全角：省略号「...」在半角态先识别为点号串，避免被逐点转成句号。
        val (collapsed, collapsedRuns) = collapseRepeated(noIndent)
        val (fullWidth, fullWidthConverted) = convertHalfFull(collapsed)
        val (compressed, whitespaceCompressed) = compressInteriorWhitespace(fullWidth)

        val mark = when {
            collapsedRuns > 0 -> Mark2.CLAMPED
            fullWidthConverted > 0 -> Mark2.ASSUMED
            else -> Mark2.PLAIN
        }

        return PunctReport2(
            original = text,
            normalized = compressed,
            fullWidthConverted = fullWidthConverted,
            collapsedRuns = collapsedRuns,
            leadingIndentStripped = leadingIndentStripped,
            invisibleRemoved = invisibleRemoved,
            whitespaceCompressed = whitespaceCompressed,
            mark = mark,
            invalid = false,
        )
    }

    /** 清除不可见字符，返回（结果文本，清除个数）。 */
    fun cleanInvisible(text: String): Pair<String, Int> {
        var removed = 0
        val sb = StringBuilder(text.length)
        for (c in text) {
            if (c in INVISIBLE) {
                removed++
            } else {
                sb.append(c)
            }
        }
        return sb.toString() to removed
    }

    /** 剥离段首缩进空白（空格 / Tab / 全角空格 / 不换行空格），返回（结果，剥离字符数）。 */
    fun stripLeadingIndent(text: String): Pair<String, Int> {
        var i = 0
        while (i < text.length && text[i] in SPACE_CHARS) i++
        return text.substring(i) to i
    }

    /** 单个半角标点对应的全角形式；非半角标点返回 null。 */
    fun halfToFullPunctuation(ch: Char): Char? = HALF_TO_FULL[ch]

    /** 半角归全角；夹在两个数字之间的小数点按小数点保留，不误伤小数。 */
    private fun convertHalfFull(text: String): Pair<String, Int> {
        var count = 0
        val sb = StringBuilder(text.length)
        var prevDigit = false
        for (i in text.indices) {
            val c = text[i]
            val nextDigit = i + 1 < text.length && text[i + 1].isDigit()
            val decimalPoint = c == '.' && prevDigit && nextDigit
            val full = HALF_TO_FULL[c]
            if (full != null && !decimalPoint) {
                sb.append(full)
                count++
            } else {
                sb.append(c)
            }
            prevDigit = c.isDigit()
        }
        return sb.toString() to count
    }

    /** 压缩叠用标点：省略号类压为「……」，其余叠用压到两个；返回（结果，压缩段数）。 */
    private fun collapseRepeated(text: String): Pair<String, Int> {
        val sb = StringBuilder(text.length)
        var runs = 0
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c !in PUNCT_CHARS) {
                sb.append(c)
                i++
                continue
            }
            var j = i
            while (j < text.length && text[j] == c) j++
            val len = j - i
            when {
                (c == '.' || c == '…') && len >= 2 -> {
                    sb.append("……")
                    if (len > 2) runs++
                }
                len > 2 -> {
                    sb.append(c).append(c)
                    runs++
                }
                else -> sb.append(c)
            }
            i = j
        }
        return sb.toString() to runs
    }

    /** 段内连续空白压成一个空格；换行保留；返回（结果，被压缩的空白字符数）。 */
    private fun compressInteriorWhitespace(text: String): Pair<String, Int> {
        var compressed = 0
        val sb = StringBuilder(text.length)
        var inRun = false
        for (c in text) {
            when {
                c == '\n' -> {
                    sb.append(c)
                    inRun = false
                }
                c in SPACE_CHARS -> {
                    if (inRun) {
                        compressed++
                    } else {
                        sb.append(' ')
                        inRun = true
                    }
                }
                else -> {
                    sb.append(c)
                    inRun = false
                }
            }
        }
        return sb.toString() to compressed
    }
}
