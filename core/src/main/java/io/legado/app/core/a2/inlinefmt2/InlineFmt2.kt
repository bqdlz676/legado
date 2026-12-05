package io.legado.app.core.a2.inlinefmt2

/**
 * 内联标记解析内核（纯计算）。
 *
 * 职责边界：只吃 `String`，输出只读节点树；不读文件、不接 IO、不持线程与全局可变状态。
 * 覆盖：`**粗**` / `*斜*` / `` `码` `` / `~~删~~` 栈式配对、内层递归、未闭合留痕、
 * 嵌套深度上限降级、交叉嵌套校验。块级标题 / 列表归上层，本件只处理行内标记。
 */
object InlineFmt2 {

    /** 嵌套深度上限：栈深达到上限后，再遇开标记降级为普通文本。 */
    const val MAX_DEPTH: Int = 3

    /** 解析回执累加计数；实例私有，不构成全局可变状态。 */
    private class Counters(
        var unclosed: Int = 0,
        var cross: Int = 0,
        var depthClamped: Int = 0,
    )

    /** 栈帧：开标记位置、文本起址与待挂接的子节点容器。 */
    private class Frame(
        val marker: Marker2,
        val start: Int,
        val openEnd: Int,
        val children: MutableList<InlineNode2> = mutableListOf(),
    )

    /**
     * 解析整段行内文本。
     */
    fun parse(text: String): InlineDoc2 {
        if (text.isEmpty()) {
            return InlineDoc2(emptyList(), 0, 0, 0, InlineMark2.PLAIN)
        }
        val counters = Counters()
        val nodes = parseRun(text, 0, text.length, counters)

        val mark = when {
            counters.unclosed > 0 || counters.cross > 0 -> InlineMark2.INVALID
            counters.depthClamped > 0 -> InlineMark2.CLAMPED
            else -> InlineMark2.PLAIN
        }
        return InlineDoc2(
            nodes = nodes,
            unclosedCount = counters.unclosed,
            crossNestedCount = counters.cross,
            depthClampedCount = counters.depthClamped,
            mark = mark,
        )
    }

    /** 栈式扫描一段文本；下标全程基于原文全局坐标。 */
    private fun parseRun(
        text: String,
        from: Int,
        end: Int,
        counters: Counters,
    ): List<InlineNode2> {
        val root = mutableListOf<InlineNode2>()
        val stack = mutableListOf<Frame>()
        var plainStart = from
        var i = from

        fun container(): MutableList<InlineNode2> =
            if (stack.isEmpty()) root else stack.last().children

        fun addPlain(endPos: Int) {
            if (endPos > plainStart) {
                container().add(plainNode(text, plainStart, endPos))
            }
        }

        fun emit(frame: Frame, closePos: Int, mark: InlineMark2, reason: String?) {
            val node = InlineNode2(
                kind = frame.marker.kind,
                text = text.substring(frame.openEnd, closePos),
                start = frame.start,
                end = closePos,
                children = frame.children.toList(),
                mark = mark,
                reason = reason,
            )
            container().add(node)
        }

        while (i < end) {
            val topBefore = stack.lastOrNull()
            // 行内码内部逐字保留：标记字形不参与配对。
            val inCode = topBefore?.marker?.kind == InlineKind2.CODE
            val marker = if (inCode) null else InlineMarker2.matchAt(text, i)
            if (marker == null) {
                i++
                continue
            }

            val top = stack.lastOrNull()
            val sameKindIndex = stack.indexOfLast { it.marker.kind == marker.kind }

            when {
                top != null && sameKindIndex == stack.lastIndex -> {
                    // 正常闭合：栈顶同种类标记出栈。
                    addPlain(i)
                    val frame = stack.removeAt(stack.lastIndex)
                    emit(frame, i, InlineMark2.PLAIN, null)
                    plainStart = i + marker.width
                    i += marker.width
                }
                sameKindIndex >= 0 -> {
                    // 交叉嵌套：闭合标记落在非栈帧顶部，跨层收口。
                    counters.cross++
                    addPlain(i)
                    while (stack.size - 1 > sameKindIndex) {
                        val upper = stack.removeAt(stack.lastIndex)
                        emit(upper, i, InlineMark2.INVALID, "cross-nested")
                    }
                    val frame = stack.removeAt(sameKindIndex)
                    emit(frame, i, InlineMark2.INVALID, "cross-nested")
                    plainStart = i + marker.width
                    i += marker.width
                }
                stack.size >= MAX_DEPTH -> {
                    // 深度越界：开标记降级为普通文本，不再入栈。
                    counters.depthClamped++
                    i += marker.width
                }
                else -> {
                    // 开标记入栈。
                    addPlain(i)
                    stack.add(Frame(marker, i, i + marker.width))
                    plainStart = i + marker.width
                    i += marker.width
                }
            }
        }

        // 栈内残留帧：标记未闭合，文本保留到段尾并留痕。
        while (stack.isNotEmpty()) {
            val frame = stack.removeAt(stack.lastIndex)
            counters.unclosed++
            emit(frame, end, InlineMark2.INVALID, "unclosed-${frame.marker.symbol}")
        }
        addPlain(end)
        return root
    }

    private fun plainNode(text: String, start: Int, end: Int): InlineNode2 =
        InlineNode2(
            kind = InlineKind2.PLAIN,
            text = text.substring(start, end),
            start = start,
            end = end,
            children = emptyList(),
            mark = InlineMark2.PLAIN,
            reason = null,
        )
}
