package io.legado.app.core.a2.para2

/**
 * 段落归一内核（para2）：多空行合并、首行缩进 / 悬挂判定、段间空行规范、软换行判定。
 *
 * 纯算口径：入参不可变，出参只读回执；不读时钟、不联网、不做 IO、不持线程、
 * 无可变全局。单趟扫描，同一输入产出唯一归一回执；行偏移回源到原串下标。
 *
 * 归一规则：
 * - 空行只作块间分隔；连续空行合并为一个分隔，多余空行计入 [ParaReport2.blankMerged]。
 * - 缩进判定：首行有缩进其余顶格 → 首行缩进；首行顶格其余缩进 → 悬挂缩进；
 *   规则不一致 → 混合形态（ASSUMED 留痕）。
 * - 软换行：同一块内相邻非空行之间的接续判定为段内软换行，不计段界。
 * - CRLF / 孤立 CR 在拆行时收拢为 LF 口径，不进入归一文本。
 */
object ParagraphKernel2 {

    private data class RawLine(
        val text: String,
        val start: Int,
        val end: Int,
        val blank: Boolean,
        val leading: Int,
    )

    /**
     * 段落归一入口。
     *
     * @param source 待归一串
     * @param maxBlocks 归一块数安全上限；超出时钳制为前 maxBlocks 块，标 CLAMPED
     */
    fun normalize(source: String, maxBlocks: Int = Int.MAX_VALUE): ParaReport2 {
        if (source.isBlank()) {
            return ParaReport2(emptyList(), ParaMark2.INVALID, 0, 0)
        }

        val raw = splitRawLines(source)
        val totalBlank = raw.count { it.blank }

        // 按空行切块：空行关闭当前块；连续空行不产生空块。
        val blockLines = mutableListOf<MutableList<RawLine>>()
        var current = mutableListOf<RawLine>()
        for (line in raw) {
            if (line.blank) {
                if (current.isNotEmpty()) {
                    blockLines += current
                    current = mutableListOf()
                }
            } else {
                current += line
            }
        }
        if (current.isNotEmpty()) blockLines += current

        val separators = if (blockLines.isEmpty()) 0 else blockLines.size - 1
        val blankMerged = (totalBlank - separators).coerceAtLeast(0)

        val blocks = mutableListOf<ParaBlock2>()
        var softWraps = 0
        var mixedIndent = false

        for ((ordinal, lines) in blockLines.withIndex()) {
            val paraLines = lines.mapIndexed { index, rawLine ->
                softWraps += if (index == 0) 0 else 1
                ParaLine2(
                    text = rawLine.text,
                    rawStart = rawLine.start,
                    rawEnd = rawLine.end,
                    leadingWhitespace = rawLine.leading,
                    softBreak = index != 0,
                )
            }
            val indent = detectIndent(lines)
            if (indent == IndentKind2.MIXED) mixedIndent = true
            blocks += ParaBlock2(
                ordinal = ordinal,
                text = paraLines.joinToString("\n") { it.text },
                lines = paraLines,
                indent = indent,
            )
        }

        var mark = ParaMark2.PLAIN
        if (mixedIndent) mark = ParaMark2.ASSUMED

        var clamped = false
        if (blocks.size > maxBlocks) {
            blocks.subList(maxBlocks, blocks.size).clear()
            clamped = true
        }
        if (clamped) mark = ParaMark2.CLAMPED

        return ParaReport2(
            blocks = blocks.toList(),
            mark = mark,
            blankMerged = blankMerged,
            softWrapCount = softWraps,
        )
    }

    /** 拆原始行：记录原串偏移，收拢 CRLF / CR，判定空行与行首空白数。 */
    private fun splitRawLines(source: String): List<RawLine> {
        val n = source.length
        val out = mutableListOf<RawLine>()
        var pos = 0
        while (pos <= n) {
            val nl = source.indexOf('\n', pos).let { if (it == -1) n else it }
            var lineEnd = nl
            if (lineEnd > pos && source[lineEnd - 1] == '\r') lineEnd--
            val rawText = source.substring(pos, lineEnd)
            val leading = leadingWhitespace(rawText)
            out += RawLine(
                text = rawText.trim(),
                start = pos,
                end = lineEnd,
                blank = rawText.trim().isEmpty(),
                leading = leading,
            )
            pos = nl + 1
            if (nl == n) break
        }
        return out
    }

    private fun leadingWhitespace(text: String): Int {
        var count = 0
        while (count < text.length && text[count].isWhitespace()) count++
        return count
    }

    /** 缩进形态判定：首行缩进 / 悬挂 / 顶格 / 混合。 */
    private fun detectIndent(lines: List<RawLine>): IndentKind2 {
        if (lines.all { it.leading == 0 }) return IndentKind2.NONE
        val first = lines.first().leading
        val rest = lines.drop(1).map { it.leading }
        if (first > 0 && rest.all { it == 0 }) return IndentKind2.FIRST_LINE
        if (first == 0 && rest.all { it > 0 }) return IndentKind2.HANGING
        return IndentKind2.MIXED
    }
}
