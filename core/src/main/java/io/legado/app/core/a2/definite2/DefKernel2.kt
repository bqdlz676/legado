package io.legado.app.core.a2.definite2

/**
 * definite2 定义块内核：术语 / 释义配对、多行释义续行合并、
 * 空释义标注、缩进推断层级与块边界识别。
 *
 * 纯函数、不可变入参出参；不读文件、不联网、不持线程、无可变全局；不引正则。
 * 本层只做行级术语与释义的静态归并，不做正文排版、不渲染版面。
 */
object DefKernel2 {

    /**
     * 从 [start] 起解析一个定义块。
     *
     * 配对口径：
     * - 内联形态：行内首个 `:` / `：` 前为术语、后为释义。
     * - 两行形态：术语行后缩进更深的行逐行并入释义，直至回缩进 / 空行 / 块外文本。
     * - 释义续行以空格合并；空释义（内联冒号后空白或续行全空白）单独标注。
     * - 层级按续行缩进差除以续行单位；跳过多层收回为 1 层，记 CLAMPED。
     */
    fun parseBlock(lines: List<String>, start: Int): DefBlock2? {
        if (start < 0 || start >= lines.size) return null
        val first = lines[start]
        if (first.isBlank()) return null
        val firstIndent = DefPair2.leadingSpaces(first)
        val firstInline = DefPair2.splitInline(first)
        val nextIsCont = start + 1 < lines.size && DefPair2.isContinuation(lines[start + 1], firstIndent)
        if (firstInline == null && !nextIsCont) return null

        val entries = mutableListOf<DefEntry2>()
        val issues = mutableListOf<String>()
        var i = start

        while (i < lines.size) {
            val line = lines[i]
            if (line.isBlank()) break
            val indent = DefPair2.leadingSpaces(line)
            if (indent > firstIndent) {
                i++
                continue
            }
            val entryInline = DefPair2.splitInline(line)
            val nextCont = i + 1 < lines.size && DefPair2.isContinuation(lines[i + 1], indent)
            if (entryInline == null && !nextCont) break

            val term = entryInline?.first ?: line.trim()
            val defLines = mutableListOf<String>()
            if (entryInline != null) defLines.add(entryInline.second)
            var j = i + 1
            var contIndent = indent
            while (j < lines.size && DefPair2.isContinuation(lines[j], indent)) {
                contIndent = DefPair2.leadingSpaces(lines[j])
                defLines.add(lines[j].trim())
                j++
            }

            val depth = contIndent - indent
            val rawLevel = depth / DefPair2.CONTINUE_MIN_INDENT
            val residual = depth % DefPair2.CONTINUE_MIN_INDENT != 0
            val clamped = rawLevel > 1
            val level = if (clamped) 1 else rawLevel
            val emptyDef = defLines.all { it.isEmpty() }
            val joined = defLines.filter { it.isNotEmpty() }.joinToString(" ")

            val mark = when {
                term.isEmpty() -> Definite2Mark2.INVALID
                clamped -> Definite2Mark2.CLAMPED
                emptyDef || residual -> Definite2Mark2.ASSUMED
                else -> Definite2Mark2.PLAIN
            }
            if (clamped) issues.add("level-clamp@$i")
            if (emptyDef) issues.add("empty-def@$i")

            entries.add(
                DefEntry2(
                    index = i,
                    term = term,
                    definition = defLines,
                    joined = joined,
                    level = level,
                    emptyDef = emptyDef,
                    inline = entryInline != null,
                    mark = mark,
                    rawTerm = line,
                ),
            )
            i = j
        }

        if (entries.isEmpty()) return null
        val consumedLines = i - start
        val blockMark = when {
            entries.any { it.mark == Definite2Mark2.INVALID } -> Definite2Mark2.INVALID
            entries.any { it.mark == Definite2Mark2.CLAMPED } -> Definite2Mark2.CLAMPED
            entries.any { it.mark == Definite2Mark2.ASSUMED } -> Definite2Mark2.ASSUMED
            else -> Definite2Mark2.PLAIN
        }
        return DefBlock2(
            entries = entries,
            baseIndent = firstIndent,
            consumedLines = consumedLines,
            mark = blockMark,
            issues = issues,
        )
    }

    /**
     * 整份行表扫描：逐行试探定义块；未入账行计入 [DefScan2.nonEntryLines]。
     */
    fun scan(lines: List<String>): DefScan2 {
        if (lines.isEmpty()) {
            return DefScan2(blocks = emptyList(), scannedLines = 0, nonEntryLines = 0)
        }
        val blocks = mutableListOf<DefBlock2>()
        var nonEntry = 0
        var i = 0
        while (i < lines.size) {
            val block = parseBlock(lines, i)
            if (block == null) {
                nonEntry++
                i++
            } else {
                blocks.add(block)
                i += block.consumedLines
            }
        }
        return DefScan2(blocks = blocks, scannedLines = lines.size, nonEntryLines = nonEntry)
    }
}
