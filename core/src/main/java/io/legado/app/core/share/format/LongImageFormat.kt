package io.legado.app.core.share.format

/**
 * 长图分段：正文按「每段最多字数 + 每段最少行数」切成纵向长图的若干屏。
 *
 * 为什么归 core：分段边界与最少行数约束是纯规则，不碰画布 / 网络 / 存储；本件不读
 * 时钟、不读全局状态，不 import `android.*` 与 `io.legado.app.ui.*`（纯度闸机械判红）。
 * 长图画布合成、行距与字号归接线层，本件只出每屏文字行与字数。
 *
 * 〔口径冻结〕
 * - 贪心累行：当前屏装得下下一段就并入；装不下且当前屏已达最少行数，另起一屏。
 * - 最少行数让位于字数硬上限：当前屏不足最少行数但并入下一段必超字数上限时，照常并入
 *   后闭屏，不为凑行数撑爆单屏字数。
 * - 单段自身超字数上限时按字数硬切，切口留「…」；各屏序号 1 起始，顺序即阅读顺序。
 * - 空白段落先剔除；纯函数，不改动入参列表。
 */
object LongImageFormat {

    /** 单屏默认最多字数（字）；超过即闭屏另起。 */
    const val DEFAULT_MAX_CHARS: Int = 600

    /** 单屏默认最少行数；不足行数仍受字数硬上限约束，不强行凑行。 */
    const val DEFAULT_MIN_LINES: Int = 3

    /**
     * 单屏产物（不可变纯数据）。
     *
     * @param index 屏序号（1 起始）
     * @param lines 屏内文字行；顺序即阅读顺序
     * @param charCount 屏内字数（不含换行符）
     */
    data class LongSegment(
        val index: Int,
        val lines: List<String>,
        val charCount: Int,
    )

    /**
     * 把段落表切成长图分屏。
     *
     * @param paragraphs 正文段落表；空白段先剔除。
     * @param maxCharsPerSegment 单屏字数上限；< 1 兜底为 1。
     * @param minLinesPerSegment 单屏最少行数；< 1 兜底为 1。
     */
    fun segment(
        paragraphs: List<String>,
        maxCharsPerSegment: Int = DEFAULT_MAX_CHARS,
        minLinesPerSegment: Int = DEFAULT_MIN_LINES,
    ): List<LongSegment> {
        val maxChars = if (maxCharsPerSegment < 1) 1 else maxCharsPerSegment
        val minLines = if (minLinesPerSegment < 1) 1 else minLinesPerSegment
        val clean = paragraphs.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return emptyList()

        val segments = mutableListOf<MutableList<String>>()
        var current = mutableListOf<String>()
        var currentCount = 0
        for (paragraph in clean) {
            for (piece in hardSplit(paragraph, maxChars)) {
                val wouldOverflow = currentCount + piece.length > maxChars
                val reachMinLines = current.size >= minLines
                if (wouldOverflow && current.isNotEmpty() && reachMinLines) {
                    segments += current
                    current = mutableListOf()
                    currentCount = 0
                }
                current += piece
                currentCount += piece.length
                if (currentCount > maxChars) {
                    // 最少行数让位于字数硬上限：并入后已越上限就立刻闭屏，不把超长屏留到最后。
                    segments += current
                    current = mutableListOf()
                    currentCount = 0
                }
            }
        }
        if (current.isNotEmpty()) segments += current

        return segments.mapIndexed { index, lines ->
            LongSegment(
                index = index + 1,
                lines = lines,
                charCount = lines.sumOf { it.length },
            )
        }
    }

    /** 单段硬切：段长 ≤ 上限整段返回；超限按上限切片，非末片预留一字给「…」留痕。 */
    private fun hardSplit(paragraph: String, maxChars: Int): List<String> {
        if (paragraph.length <= maxChars) return listOf(paragraph)
        val out = mutableListOf<String>()
        var cursor = 0
        while (cursor < paragraph.length) {
            val last = cursor + maxChars >= paragraph.length
            val end = if (last) paragraph.length else (cursor + maxChars - 1).coerceAtLeast(cursor + 1)
            val slice = paragraph.substring(cursor, end)
            out += if (last) slice else slice + "…"
            cursor = end
        }
        return out
    }
}
