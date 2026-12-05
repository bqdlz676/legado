package io.legado.app.core.a2.listmk2

/**
 * listmk2 列表标记内核：有序 / 无序识别、多级缩进层级、起始序号、
 * 松散紧密判定、块终止条件。
 *
 * 纯函数、不可变入参出参；不读文件、不联网、不持线程、无可变全局；不引正则。
 * 本层只做行级标记与层级静态分析，不做正文排版、不渲染版面。
 */
object ListKernel2 {

    /**
     * 从 [start] 起解析一个列表块。
     *
     * 终止口径：
     * - 首行非条目标记：返回 null（不计入列表块）。
     * - 条目行缩进小于基准缩进、或遇到非条目行：块终止，块外文本不并入。
     * - 空行只记松散间隔，不终止块；连续空行后再遇条目仍入账同一块。
     * - 层级一次跳过多层被收回为上一层 +1，记 CLAMPED；缩进残差记 ASSUMED。
     */
    fun parseBlock(lines: List<String>, start: Int): ListBlock2? {
        if (start < 0 || start >= lines.size) return null
        val first = ListMark2.matchMarker(lines[start]) ?: return null
        val baseIndent = first.indent

        val items = mutableListOf<ListItem2>()
        val issues = mutableListOf<String>()
        var prevLevel = 0
        var clampedAny = false
        var residualAny = false
        var blankGap = false
        var loose = false
        var i = start

        while (i < lines.size) {
            val line = lines[i]
            if (line.isBlank()) {
                blankGap = true
                i++
                continue
            }
            val match = ListMark2.matchMarker(line) ?: break
            if (match.indent < baseIndent) break

            val (rawLevel, residual) = ListMark2.levelOf(match.indent, baseIndent)
            val level = if (rawLevel > prevLevel + 1) {
                clampedAny = true
                issues.add("level-clamp@$i")
                prevLevel + 1
            } else {
                rawLevel
            }
            if (residual) residualAny = true

            val marker = ListMarker2(
                kind = match.kind,
                bullet = match.bullet,
                number = match.number,
                indent = match.indent,
                level = level,
            )
            items.add(ListItem2(index = i, marker = marker, text = match.text, raw = line))
            if (blankGap) {
                loose = true
                blankGap = false
            }
            prevLevel = level
            i++
        }
        val consumedLines = i - start

        if (items.isEmpty()) {
            return ListBlock2(
                items = emptyList(),
                startNumber = null,
                tightness = Tightness2.TIGHT,
                maxLevel = 0,
                mixedBullets = false,
                consumedLines = consumedLines,
                mark = List2Mark2.INVALID,
                issues = listOf("no-item"),
            )
        }

        val ordered = items.filter { it.marker.kind == MarkerKind2.ORDERED }
        val startNumber = ordered.firstOrNull()?.marker?.number
        val unorderedBullets = items
            .filter { it.marker.kind == MarkerKind2.UNORDERED }
            .map { it.marker.bullet }
            .distinct()
        val mixedBullets = unorderedBullets.size > 1
        val maxLevel = items.maxOf { it.marker.level }
        val hasInvalidNumber = ordered.any { (it.marker.number ?: 1) <= 0 }

        val mark = when {
            hasInvalidNumber -> List2Mark2.INVALID
            clampedAny -> List2Mark2.CLAMPED
            residualAny || mixedBullets -> List2Mark2.ASSUMED
            else -> List2Mark2.PLAIN
        }
        if (hasInvalidNumber) issues.add("non-positive-number")

        return ListBlock2(
            items = items,
            startNumber = startNumber,
            tightness = if (loose) Tightness2.LOOSE else Tightness2.TIGHT,
            maxLevel = maxLevel,
            mixedBullets = mixedBullets,
            consumedLines = consumedLines,
            mark = mark,
            issues = issues,
        )
    }

    /**
     * 整份行表扫描：逐行试探列表块；未入账行计入 [ListScan2.nonItemLines]。
     */
    fun scan(lines: List<String>): ListScan2 {
        if (lines.isEmpty()) {
            return ListScan2(blocks = emptyList(), scannedLines = 0, nonItemLines = 0)
        }
        val blocks = mutableListOf<ListBlock2>()
        var nonItem = 0
        var i = 0
        while (i < lines.size) {
            val block = parseBlock(lines, i)
            if (block == null) {
                nonItem++
                i++
            } else {
                blocks.add(block)
                i += block.consumedLines
            }
        }
        return ListScan2(blocks = blocks, scannedLines = lines.size, nonItemLines = nonItem)
    }
}
