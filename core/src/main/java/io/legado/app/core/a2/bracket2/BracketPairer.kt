package io.legado.app.core.a2.bracket2

/**
 * 括号配对内核：中英括号与引号配对、嵌套深度、未闭合标注、跨行续接判定。
 *
 * 为什么用栈而不是逐对计数：嵌套结构必须靠栈归位——内层先闭、外层后闭，
 * 计数法分不清「( [ ) ]」这类错配；栈顶同类才弹出，异类闭形落 mismatch 清单。
 *
 * 纯计算：不读文件、不碰线程、不持全局可变状态；所有中间状态都是方法内局部量。
 */
object BracketPairer {

    /** 固定开形 →（种类，对应闭形）。直引号不在此表，单独走交替定向。 */
    private val OPENERS: Map<Char, Pair<BracketKind2, Char>> = mapOf(
        '(' to (BracketKind2.ROUND to ')'),
        '[' to (BracketKind2.SQUARE to ']'),
        '{' to (BracketKind2.CURLY to '}'),
        '（' to (BracketKind2.FULL_ROUND to '）'),
        '［' to (BracketKind2.FULL_SQUARE to '］'),
        '【' to (BracketKind2.BOX to '】'),
        '《' to (BracketKind2.BOOK to '》'),
        '〈' to (BracketKind2.ANGLE to '〉'),
        '“' to (BracketKind2.DOUBLE_QUOTE to '”'),
        '‘' to (BracketKind2.SINGLE_QUOTE to '’'),
        '「' to (BracketKind2.CORNER to '」'),
        '『' to (BracketKind2.WHITE_CORNER to '』'),
    )

    /** 固定闭形 → 种类。 */
    private val CLOSERS: Map<Char, BracketKind2> = buildMap {
        OPENERS.forEach { (open, pair) ->
            put(pair.second, pair.first)
        }
    }

    /** 栈帧：开形种类、开形下标、开形所在行号、压栈时深度。 */
    private class Frame(
        val kind: BracketKind2,
        val openIndex: Int,
        val openLine: Int,
        val depth: Int,
    )

    /**
     * 配对入口。
     *
     * 扫描顺序即字符序；跨行续接由开 / 闭所在行号差判定，换行本身不入栈。
     */
    fun pair(text: String): BracketReport2 {
        if (text.isBlank()) {
            return BracketReport2(
                pairs = emptyList(),
                unclosed = emptyList(),
                mismatches = emptyList(),
                maxDepth = 0,
                balance = 0,
                mark = BracketMark2.INVALID,
                invalid = true,
            )
        }

        val stack = ArrayDeque<Frame>()
        val pairs = mutableListOf<BracketPair2>()
        val mismatches = mutableListOf<Mismatch2>()
        var maxDepth = 0
        var openCount = 0
        var closeCount = 0
        var line = 0
        var doubleOpen = false
        var singleOpen = false

        for (i in text.indices) {
            val c = text[i]
            if (c == '\n') line++

            val opener = OPENERS[c]
            if (opener != null) {
                openCount++
                val depth = stack.size + 1
                stack.addLast(Frame(opener.first, i, line, depth))
                if (depth > maxDepth) maxDepth = depth
                continue
            }

            val closerKind = CLOSERS[c]
            if (closerKind != null) {
                closeCount++
                val top = stack.lastOrNull()
                if (top != null && top.kind == closerKind) {
                    stack.removeLast()
                    pairs += BracketPair2(
                        kind = top.kind,
                        openIndex = top.openIndex,
                        closeIndex = i,
                        depth = top.depth,
                        crossesLines = top.openLine != line,
                    )
                } else {
                    mismatches += Mismatch2(index = i, expected = top?.kind, actual = c)
                }
                continue
            }

            // 半角直双引号：先见为开、再见为闭，交替定向（推定）。
            if (c == '"') {
                if (!doubleOpen) {
                    openCount++
                    val depth = stack.size + 1
                    stack.addLast(Frame(BracketKind2.DOUBLE_QUOTE, i, line, depth))
                    if (depth > maxDepth) maxDepth = depth
                    doubleOpen = true
                } else {
                    closeCount++
                    val top = stack.lastOrNull()
                    if (top != null && top.kind == BracketKind2.DOUBLE_QUOTE) {
                        stack.removeLast()
                        pairs += BracketPair2(
                            kind = top.kind,
                            openIndex = top.openIndex,
                            closeIndex = i,
                            depth = top.depth,
                            crossesLines = top.openLine != line,
                        )
                    } else {
                        mismatches += Mismatch2(index = i, expected = top?.kind, actual = c)
                    }
                    doubleOpen = false
                }
                continue
            }

            // 半角直单引号：同双引号交替定向。
            if (c == '\'') {
                if (!singleOpen) {
                    openCount++
                    val depth = stack.size + 1
                    stack.addLast(Frame(BracketKind2.SINGLE_QUOTE, i, line, depth))
                    if (depth > maxDepth) maxDepth = depth
                    singleOpen = true
                } else {
                    closeCount++
                    val top = stack.lastOrNull()
                    if (top != null && top.kind == BracketKind2.SINGLE_QUOTE) {
                        stack.removeLast()
                        pairs += BracketPair2(
                            kind = top.kind,
                            openIndex = top.openIndex,
                            closeIndex = i,
                            depth = top.depth,
                            crossesLines = top.openLine != line,
                        )
                    } else {
                        mismatches += Mismatch2(index = i, expected = top?.kind, actual = c)
                    }
                    singleOpen = false
                }
            }
        }

        val unclosed = stack.map { frame ->
            Unclosed2(
                kind = frame.kind,
                openIndex = frame.openIndex,
                partial = text.substring(frame.openIndex),
            )
        }

        val usedStraightQuote = pairs.any {
            it.kind == BracketKind2.DOUBLE_QUOTE || it.kind == BracketKind2.SINGLE_QUOTE
        }
        val mark = when {
            mismatches.isNotEmpty() -> BracketMark2.CLAMPED
            usedStraightQuote -> BracketMark2.ASSUMED
            pairs.isEmpty() -> BracketMark2.PLAIN
            else -> BracketMark2.PLAIN
        }

        return BracketReport2(
            pairs = pairs,
            unclosed = unclosed,
            mismatches = mismatches,
            maxDepth = maxDepth,
            balance = openCount - closeCount,
            mark = mark,
            invalid = false,
        )
    }

    /** 字形是否为固定开形；非开形返回 null。 */
    fun openerKind(ch: Char): BracketKind2? = OPENERS[ch]?.first

    /** 字形是否为固定闭形；非闭形返回 null。 */
    fun closerKind(ch: Char): BracketKind2? = CLOSERS[ch]
}
