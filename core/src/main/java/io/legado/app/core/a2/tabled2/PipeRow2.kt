package io.legado.app.core.a2.tabled2

/**
 * tabled2 辅助件：管道行切分、转义竖线还原、对齐行识别。
 *
 * 全部字符扫描自实现，不引正则；反斜杠为唯一转义符，`\|` 是竖线字面量、`\\` 是反斜杠字面量。
 */
internal object PipeRow2 {

    /** 对齐片段允许出现的字符：连字符与冒号。 */
    private const val DASH = '-'
    private const val COLON = ':'
    private const val PIPE = '|'
    private const val BACKSLASH = '\\'

    /**
     * 按未转义竖线切分行文本；行首 / 行尾裸竖线产生的空段只剥离首尾各一段。
     *
     * @return 片段列表（保留反斜杠原样，转义还原归 [unescape]）
     */
    fun splitPipe(line: String): List<String> {
        val segments = mutableListOf<String>()
        val sb = StringBuilder()
        var i = 0
        var escaped = false
        while (i < line.length) {
            val ch = line[i]
            if (escaped) {
                sb.append(ch)
                escaped = false
                i++
                continue
            }
            if (ch == BACKSLASH) {
                escaped = true
                sb.append(ch)
                i++
                continue
            }
            if (ch == PIPE) {
                segments.add(sb.toString())
                sb.clear()
                i++
                continue
            }
            sb.append(ch)
            i++
        }
        if (escaped) sb.append(BACKSLASH)
        segments.add(sb.toString())

        var start = 0
        var end = segments.size
        val trimmed = line.trim()
        if (segments.isNotEmpty() && trimmed.startsWith(PIPE) && segments.first().isBlank()) start = 1
        if (segments.size > start && trimmed.endsWith(PIPE) && segments.last().isBlank()) end = segments.size - 1
        return segments.subList(start, end)
    }

    /**
     * 还原转义：`\|` → `|`，`\\` → `\`；其余 `\x` 保留反斜杠原样兜底。
     *
     * @return 还原后文本与「是否命中转义」标记
     */
    fun unescape(raw: String): Pair<String, Boolean> {
        val sb = StringBuilder()
        var escaped = false
        var hit = false
        for (ch in raw) {
            if (escaped) {
                if (ch == PIPE || ch == BACKSLASH) {
                    sb.append(ch)
                    hit = true
                } else {
                    sb.append(BACKSLASH)
                    sb.append(ch)
                }
                escaped = false
            } else if (ch == BACKSLASH) {
                escaped = true
            } else {
                sb.append(ch)
            }
        }
        if (escaped) sb.append(BACKSLASH)
        return sb.toString() to hit
    }

    /** 由原始片段构造单元格回执：首尾裁剪 + 转义还原 + 空单元格判定。 */
    fun cellOf(raw: String): TableCell2 {
        val trimmed = raw.trim()
        val (text, escaped) = unescape(trimmed)
        return TableCell2(
            text = text,
            raw = raw,
            escaped = escaped,
            empty = trimmed.isEmpty(),
        )
    }

    /** 对齐片段是否合法：只由连字符与冒号组成，且至少含一个连字符。 */
    fun isAlignSegment(segment: String): Boolean {
        val body = segment.trim()
        if (body.isEmpty()) return false
        var hasDash = false
        for (ch in body) {
            when (ch) {
                DASH -> hasDash = true
                COLON -> Unit
                else -> return false
            }
        }
        return hasDash
    }

    /** 解析单个对齐片段为对齐族。 */
    fun alignOf(segment: String): CellAlign2 {
        val body = segment.trim()
        val leftColon = body.startsWith(COLON)
        val rightColon = body.endsWith(COLON)
        return when {
            leftColon && rightColon -> CellAlign2.CENTER
            leftColon -> CellAlign2.LEFT
            rightColon -> CellAlign2.RIGHT
            else -> CellAlign2.NONE
        }
    }

    /** 整行是否为对齐行：切出的每一片段都是合法对齐片段。 */
    fun isAlignRow(line: String): Boolean {
        val segments = splitPipe(line)
        if (segments.isEmpty()) return false
        return segments.all { isAlignSegment(it) }
    }

    /** 是否含有未转义竖线（管道行粗判）。 */
    fun hasUnescapedPipe(line: String): Boolean {
        var escaped = false
        for (ch in line) {
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == BACKSLASH) {
                escaped = true
                continue
            }
            if (ch == PIPE) return true
        }
        return false
    }
}
