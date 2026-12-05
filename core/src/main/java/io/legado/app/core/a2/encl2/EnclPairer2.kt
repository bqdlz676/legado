package io.legado.app.core.a2.encl2

/**
 * 括号配对内核：`()（）[]【】{}《》<>` 混配、深度上限、跨行容错、错配下标留痕。
 *
 * 为什么用栈而不是逐对计数：嵌套结构必须靠栈归位——内层先闭、外层后闭，
 * 计数法分不清「( [ ) ]」这类错配；栈顶同族才弹出，异类 / 游离闭形落 mismatch 清单。
 * 半全角同族混配，宽形差异由回执 widthMixed 单列；跨行不拒配，只留 crossesLines 痕。
 *
 * 纯计算：不读文件、不碰线程、不持全局可变状态；所有中间状态都是方法内局部量。
 */
object EnclPairer2 {

    /** 默认嵌套深度上限：超出即截留开形，不压栈。 */
    const val DEFAULT_MAX_DEPTH: Int = 3

    /** 栈帧：种类、开形下标、开形所在行号、压栈时深度、开形是否半角。 */
    private class Frame(
        val kind: EnclKind2,
        val openIndex: Int,
        val openLine: Int,
        val depth: Int,
        val openHalf: Boolean,
    )

    /**
     * 配对入口。
     *
     * @param text 待扫描原文
     * @param maxDepth 嵌套深度上限；小于 1 回落默认上限
     */
    fun pair(text: String, maxDepth: Int = DEFAULT_MAX_DEPTH): EnclReport2 {
        if (text.isBlank()) {
            return EnclReport2(
                pairs = emptyList(),
                unclosed = emptyList(),
                mismatches = emptyList(),
                overflows = emptyList(),
                maxDepth = 0,
                balance = 0,
                mark = EnclMark2.INVALID,
                invalid = true,
            )
        }

        val cap = if (maxDepth >= 1) maxDepth else DEFAULT_MAX_DEPTH
        val stack = ArrayDeque<Frame>()
        val pairs = mutableListOf<EnclPair2>()
        val mismatches = mutableListOf<EnclMismatch2>()
        val overflows = mutableListOf<Overflow2>()
        var maxDepthSeen = 0
        var openCount = 0
        var closeCount = 0
        var line = 0

        for (i in text.indices) {
            val c = text[i]
            if (c == '\n') {
                line++
                continue
            }

            val opener = EnclGlyph2.openerOf(c)
            if (opener != null) {
                openCount++
                // 超深度上限：截留开形，不再压栈，避免深嵌套撑爆配对栈。
                if (stack.size >= cap) {
                    overflows += Overflow2(index = i, kind = opener, depthCap = cap)
                    continue
                }
                val depth = stack.size + 1
                stack.addLast(Frame(opener, i, line, depth, EnclGlyph2.isHalf(c)))
                if (depth > maxDepthSeen) maxDepthSeen = depth
                continue
            }

            val closer = EnclGlyph2.closerOf(c)
            if (closer != null) {
                closeCount++
                val top = stack.lastOrNull()
                if (top != null && top.kind == closer) {
                    stack.removeLast()
                    pairs += EnclPair2(
                        kind = top.kind,
                        openIndex = top.openIndex,
                        closeIndex = i,
                        depth = top.depth,
                        crossesLines = top.openLine != line,
                        widthMixed = top.openHalf != EnclGlyph2.isHalf(c),
                    )
                } else {
                    mismatches += EnclMismatch2(index = i, expected = top?.kind, actual = c)
                }
                continue
            }
        }

        val unclosed = stack.map { frame ->
            UnclosedEncl2(
                kind = frame.kind,
                openIndex = frame.openIndex,
                partial = text.substring(frame.openIndex),
            )
        }

        val mark = when {
            mismatches.isNotEmpty() || overflows.isNotEmpty() -> EnclMark2.CLAMPED
            else -> EnclMark2.PLAIN
        }

        return EnclReport2(
            pairs = pairs,
            unclosed = unclosed,
            mismatches = mismatches,
            overflows = overflows,
            maxDepth = maxDepthSeen,
            balance = openCount - closeCount,
            mark = mark,
            invalid = false,
        )
    }
}
