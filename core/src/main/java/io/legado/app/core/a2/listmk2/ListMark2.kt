package io.legado.app.core.a2.listmk2

/**
 * listmk2 辅助件：行首缩进计数、列表标记识别、层级换算。
 *
 * 全部字符扫描自实现，不引正则；无序符号族 `-` / `*` / `+`，有序分隔符 `.` / `)`。
 */
internal object ListMark2 {

    /** 层级缩进单位（空格数）。 */
    const val BASE_UNIT: Int = 2

    /** 无序符号族。 */
    private val BULLETS = charArrayOf('-', '*', '+')

    /** 有序分隔符族。 */
    private val DELIMITERS = charArrayOf('.', ')')

    /** 行首连续空格数；遇到首个非空白字符即停。 */
    fun leadingSpaces(line: String): Int {
        var count = 0
        for (ch in line) {
            if (ch == ' ') count++ else break
        }
        return count
    }

    /**
     * 识别一行是否为列表条目行。
     *
     * @return 标记匹配回执；非条目行返回 null
     */
    fun matchMarker(line: String): MarkerMatch? {
        val indent = leadingSpaces(line)
        if (indent >= line.length) return null
        val pos = indent
        val first = line[pos]

        val bulletIndex = BULLETS.indexOf(first)
        if (bulletIndex >= 0) {
            if (pos + 1 >= line.length || line[pos + 1] != ' ') return null
            val text = line.substring(pos + 2).trim()
            return MarkerMatch(indent, MarkerKind2.UNORDERED, first, null, text)
        }

        if (first.isDigit()) {
            var end = pos
            while (end < line.length && line[end].isDigit()) end++
            if (end >= line.length) return null
            val delimiter = line[end]
            if (DELIMITERS.indexOf(delimiter) < 0) return null
            if (end + 1 >= line.length || line[end + 1] != ' ') return null
            val number = line.substring(pos, end).toIntOrNull() ?: return null
            val text = line.substring(end + 2).trim()
            return MarkerMatch(indent, MarkerKind2.ORDERED, delimiter, number, text)
        }

        return null
    }

    /**
     * 层级换算：相对基准缩进除以单位；余数非零记推定。
     *
     * @return 原始层级与「是否存在整除残差」标记
     */
    fun levelOf(indent: Int, baseIndent: Int): Pair<Int, Boolean> {
        val depth = indent - baseIndent
        val level = depth / BASE_UNIT
        val residual = depth % BASE_UNIT != 0
        return level to residual
    }
}

/**
 * 标记匹配中间回执（不对外暴露）。
 *
 * @param indent  行首空格数
 * @param kind    标记族
 * @param bullet  无序符号或有序分隔符
 * @param number  有序序号；无序为 null
 * @param text    条目正文
 */
internal data class MarkerMatch(
    val indent: Int,
    val kind: MarkerKind2,
    val bullet: Char,
    val number: Int?,
    val text: String,
)
