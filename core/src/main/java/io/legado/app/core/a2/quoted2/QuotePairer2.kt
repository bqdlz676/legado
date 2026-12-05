package io.legado.app.core.a2.quoted2

/**
 * 引号样式内核：中英引号配对、嵌套层级、直引号转全角、缺配与错序标注。
 *
 * 为什么用栈而不是逐对计数：嵌套结构必须靠栈归位——内层先闭、外层后闭，
 * 计数法分不清「“ ‘ ” ’」这类错序；栈顶同类才弹出，异类闭形落 misordered 清单。
 *
 * 纯计算：不读文件、不碰线程、不持全局可变状态；所有中间状态都是方法内局部量。
 */
object QuotePairer2 {

    /** 栈帧：种类、开形下标、开形所在行号、压栈时深度、是否直引号转写。 */
    private class Frame(
        val kind: QuoteKind2,
        val openIndex: Int,
        val openLine: Int,
        val depth: Int,
        val converted: Boolean,
    )

    /**
     * 配对入口。
     *
     * 扫描顺序即字符序；跨行续接由开 / 闭所在行号差判定，换行本身不入栈。
     * 直引号按「先见为开、再见为闭」交替定向，同步转写为全角弯引号。
     */
    fun pair(text: String): QuoteReport2 {
        if (text.isBlank()) {
            return QuoteReport2(
                pairs = emptyList(),
                unmatchedOpens = emptyList(),
                misordered = emptyList(),
                normalized = "",
                maxDepth = 0,
                openCount = 0,
                closeCount = 0,
                mark = QuoteMark2.INVALID,
                invalid = true,
            )
        }

        val stack = ArrayDeque<Frame>()
        val pairs = mutableListOf<QuotePair2>()
        val misordered = mutableListOf<Misordered2>()
        val normalized = StringBuilder(text.length)
        var maxDepth = 0
        var openCount = 0
        var closeCount = 0
        var line = 0
        var doubleOpen = false
        var singleOpen = false

        for (i in text.indices) {
            val c = text[i]
            if (c == '\n') {
                line++
                normalized.append(c)
                continue
            }

            val opener = QuoteGlyph2.openerOf(c)
            if (opener != null) {
                openCount++
                val depth = stack.size + 1
                stack.addLast(Frame(opener.first, i, line, depth, converted = false))
                if (depth > maxDepth) maxDepth = depth
                normalized.append(QuoteGlyph2.canonicalOpen(opener.first))
                continue
            }

            val closerKind = QuoteGlyph2.closerOf(c)
            if (closerKind != null) {
                closeCount++
                val top = stack.lastOrNull()
                if (top != null && top.kind == closerKind) {
                    stack.removeLast()
                    pairs += QuotePair2(
                        kind = top.kind,
                        openIndex = top.openIndex,
                        closeIndex = i,
                        depth = top.depth,
                        converted = top.converted,
                        crossesLines = top.openLine != line,
                    )
                    normalized.append(QuoteGlyph2.canonicalClose(closerKind))
                } else {
                    misordered += Misordered2(index = i, expected = top?.kind, actual = c)
                    normalized.append(c)
                }
                continue
            }

            // 半角直双引号：先见为开、再见为闭，交替定向（推定），转全角弯双引号。
            if (c == '"') {
                if (!doubleOpen) {
                    openCount++
                    val depth = stack.size + 1
                    stack.addLast(Frame(QuoteKind2.STRAIGHT_DOUBLE, i, line, depth, converted = true))
                    if (depth > maxDepth) maxDepth = depth
                    doubleOpen = true
                    normalized.append(QuoteGlyph2.straightDouble(open = true))
                } else {
                    closeCount++
                    val top = stack.lastOrNull()
                    if (top != null && top.kind == QuoteKind2.STRAIGHT_DOUBLE) {
                        stack.removeLast()
                        pairs += QuotePair2(
                            kind = top.kind,
                            openIndex = top.openIndex,
                            closeIndex = i,
                            depth = top.depth,
                            converted = true,
                            crossesLines = top.openLine != line,
                        )
                    } else {
                        misordered += Misordered2(index = i, expected = top?.kind, actual = c)
                    }
                    doubleOpen = false
                    normalized.append(QuoteGlyph2.straightDouble(open = false))
                }
                continue
            }

            // 半角直单引号：同双引号交替定向，转全角弯单引号。
            if (c == '\'') {
                if (!singleOpen) {
                    openCount++
                    val depth = stack.size + 1
                    stack.addLast(Frame(QuoteKind2.STRAIGHT_SINGLE, i, line, depth, converted = true))
                    if (depth > maxDepth) maxDepth = depth
                    singleOpen = true
                    normalized.append(QuoteGlyph2.straightSingle(open = true))
                } else {
                    closeCount++
                    val top = stack.lastOrNull()
                    if (top != null && top.kind == QuoteKind2.STRAIGHT_SINGLE) {
                        stack.removeLast()
                        pairs += QuotePair2(
                            kind = top.kind,
                            openIndex = top.openIndex,
                            closeIndex = i,
                            depth = top.depth,
                            converted = true,
                            crossesLines = top.openLine != line,
                        )
                    } else {
                        misordered += Misordered2(index = i, expected = top?.kind, actual = c)
                    }
                    singleOpen = false
                    normalized.append(QuoteGlyph2.straightSingle(open = false))
                }
                continue
            }

            normalized.append(c)
        }

        val unmatchedOpens = stack.map { frame ->
            UnmatchedOpen2(
                kind = frame.kind,
                openIndex = frame.openIndex,
                partial = text.substring(frame.openIndex),
            )
        }

        val usedStraight = pairs.any { it.converted }
        val mark = when {
            misordered.isNotEmpty() -> QuoteMark2.CLAMPED
            usedStraight -> QuoteMark2.ASSUMED
            else -> QuoteMark2.PLAIN
        }

        return QuoteReport2(
            pairs = pairs,
            unmatchedOpens = unmatchedOpens,
            misordered = misordered,
            normalized = normalized.toString(),
            maxDepth = maxDepth,
            openCount = openCount,
            closeCount = closeCount,
            mark = mark,
            invalid = false,
        )
    }
}
