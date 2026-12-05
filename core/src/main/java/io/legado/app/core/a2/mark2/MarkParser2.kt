package io.legado.app.core.a2.mark2

/**
 * 轻标记语法解析内核：行首等级标记、列表与引用块识别、转义处理、非法标记三态判定。
 *
 * 为什么逐行独立判定：轻标记的块结构只依赖行首字形，跨行关联交给上层排版层；本内核只做
 * 单行分类与剥离，保证每条规则可单独回源测试。
 *
 * 纯计算：不读文件、不碰线程、不持全局可变状态。
 */
object MarkParser2 {

    /** 可被反斜杠转义的行首标记字形。 */
    private val ESCAPABLE = setOf('#', '-', '*', '+', '>', '•')

    /** 无序列表标记字形。 */
    private val UL_MARKS = setOf('-', '*', '+', '•')

    /** 有序列表：`1. 文本` 或 `1) 文本`。 */
    private val OL_REGEX = Regex("^(\\d+)[.)]\\s+(.*)$")

    /**
     * 解析单行：先判转义，再判标题 / 列表 / 引用；都不命中归普通正文。
     */
    fun parseLine(line: String): MarkLine2 {
        if (line.isEmpty()) return plain(line)

        // 反斜杠转义：`\# 文本` 按普通文本留形，反斜杠剥离。
        if (line[0] == '\\' && line.length > 1 && line[1] in ESCAPABLE) {
            return MarkLine2(
                kind = LineKind2.ESCAPED,
                level = 0,
                orderedIndex = null,
                text = line.substring(1),
                escaped = true,
                mark = MarkMark2.PLAIN,
            )
        }

        // 半角 # 标题：标记后必须留白或行尾，否则判非法残缺标记。
        val hashRun = prefixRun(line, '#')
        if (hashRun > 0) {
            val rest = line.substring(hashRun)
            if (rest.isNotEmpty() && !rest.first().isWhitespace()) {
                return MarkLine2(
                    kind = LineKind2.PLAIN,
                    level = 0,
                    orderedIndex = null,
                    text = line,
                    escaped = false,
                    mark = MarkMark2.INVALID,
                )
            }
            val level = minOf(hashRun, 6)
            val mark = if (hashRun > 6) MarkMark2.CLAMPED else MarkMark2.PLAIN
            return MarkLine2(
                kind = LineKind2.HEADING,
                level = level,
                orderedIndex = null,
                text = rest.trimStart(),
                escaped = false,
                mark = mark,
            )
        }

        // 全角 ＃ 标题：推定按半角井号归并。
        val fullHashRun = prefixRun(line, '＃')
        if (fullHashRun > 0) {
            val rest = line.substring(fullHashRun)
            return MarkLine2(
                kind = LineKind2.HEADING,
                level = minOf(fullHashRun, 6),
                orderedIndex = null,
                text = rest.trimStart(),
                escaped = false,
                mark = MarkMark2.ASSUMED,
            )
        }

        // 无序列表：标记后必须留白。
        if (line[0] in UL_MARKS && line.length > 1 && line[1].isWhitespace()) {
            return MarkLine2(
                kind = LineKind2.UL_ITEM,
                level = 0,
                orderedIndex = null,
                text = line.substring(2).trimStart(),
                escaped = false,
                mark = MarkMark2.PLAIN,
            )
        }

        // 有序列表。
        OL_REGEX.matchEntire(line)?.let { ol ->
            return MarkLine2(
                kind = LineKind2.OL_ITEM,
                level = 0,
                orderedIndex = ol.groupValues[1].toInt(),
                text = ol.groupValues[2],
                escaped = false,
                mark = MarkMark2.PLAIN,
            )
        }

        // 半角引用块 >。
        if (line[0] == '>') {
            return MarkLine2(
                kind = LineKind2.QUOTE,
                level = 0,
                orderedIndex = null,
                text = line.substring(1).trimStart(),
                escaped = false,
                mark = MarkMark2.PLAIN,
            )
        }

        // 全角 ＞ 引用块：推定归并。
        if (line[0] == '＞') {
            return MarkLine2(
                kind = LineKind2.QUOTE,
                level = 0,
                orderedIndex = null,
                text = line.substring(1).trimStart(),
                escaped = false,
                mark = MarkMark2.ASSUMED,
            )
        }

        return plain(line)
    }

    /**
     * 解析整块：逐行归类后汇总三态——任一非法即非法，否则按钳制 / 推定 / 正常降级。
     */
    fun parseBlock(lines: List<String>): MarkBlock2 {
        val parsed = lines.map { parseLine(it) }
        val invalidCount = parsed.count { it.mark == MarkMark2.INVALID }
        val mark = when {
            invalidCount > 0 -> MarkMark2.INVALID
            parsed.any { it.mark == MarkMark2.CLAMPED } -> MarkMark2.CLAMPED
            parsed.any { it.mark == MarkMark2.ASSUMED } -> MarkMark2.ASSUMED
            else -> MarkMark2.PLAIN
        }
        return MarkBlock2(lines = parsed, invalidCount = invalidCount, mark = mark)
    }

    /** 统计某字符在行首连续出现的个数。 */
    private fun prefixRun(s: String, ch: Char): Int {
        var n = 0
        while (n < s.length && s[n] == ch) n++
        return n
    }

    private fun plain(line: String) = MarkLine2(
        kind = LineKind2.PLAIN,
        level = 0,
        orderedIndex = null,
        text = line,
        escaped = false,
        mark = MarkMark2.PLAIN,
    )
}
