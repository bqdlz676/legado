package io.legado.app.core.a2.inlinefmt2

/**
 * 内联解析画像只读快照。
 *
 * 为什么按形态分项计数：上层要对账「粗 / 斜 / 码 / 删各几处、未闭合几个、
 * 交叉几对、深度降级几处、非法节点几个」，混在一个总数里无法定位解析支路。
 *
 * @param rounds 解析轮次
 * @param nodeCount 节点总数（含普通段与内层节点）
 * @param plainCount 普通文本段数
 * @param boldCount 粗体节点数
 * @param italicCount 斜体节点数
 * @param codeCount 行内码节点数
 * @param delCount 删除线节点数
 * @param unclosedCount 未闭合标记数
 * @param crossNestedCount 交叉嵌套对数
 * @param depthClampedCount 深度越界降级数
 * @param invalidCount 非法节点数
 * @param assumedCount 推定节点数
 * @param clampedCount 钳制节点数
 */
data class InlineFmtStats2(
    val rounds: Int,
    val nodeCount: Int,
    val plainCount: Int,
    val boldCount: Int,
    val italicCount: Int,
    val codeCount: Int,
    val delCount: Int,
    val unclosedCount: Int,
    val crossNestedCount: Int,
    val depthClampedCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: InlineFmtStats2 = InlineFmtStats2(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            nodeCount: Int,
            plainCount: Int,
            boldCount: Int,
            italicCount: Int,
            codeCount: Int,
            delCount: Int,
            unclosedCount: Int,
            crossNestedCount: Int,
            depthClampedCount: Int,
            invalidCount: Int,
            assumedCount: Int,
            clampedCount: Int,
        ): InlineFmtStats2 = InlineFmtStats2(
            rounds = rounds,
            nodeCount = nodeCount,
            plainCount = plainCount,
            boldCount = boldCount,
            italicCount = italicCount,
            codeCount = codeCount,
            delCount = delCount,
            unclosedCount = unclosedCount,
            crossNestedCount = crossNestedCount,
            depthClampedCount = depthClampedCount,
            invalidCount = invalidCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
        )
    }
}

/**
 * 可变累加器：文档回执就地递增，取 [snapshot] 冻结一帧上报。
 * 累加器为实例私有字段，不构成全局可变状态。
 */
class InlineFmtStats2Recorder {

    private var rounds = 0
    private var nodeCount = 0
    private var plainCount = 0
    private var boldCount = 0
    private var italicCount = 0
    private var codeCount = 0
    private var delCount = 0
    private var unclosedCount = 0
    private var crossNestedCount = 0
    private var depthClampedCount = 0
    private var invalidCount = 0
    private var assumedCount = 0
    private var clampedCount = 0

    /** 上报一篇文档回执，子树递归遍历计数。 */
    fun recordDoc(doc: InlineDoc2) {
        rounds++
        unclosedCount += doc.unclosedCount
        crossNestedCount += doc.crossNestedCount
        depthClampedCount += doc.depthClampedCount
        walk(doc.nodes) { node ->
            nodeCount++
            when (node.kind) {
                InlineKind2.PLAIN -> plainCount++
                InlineKind2.BOLD -> boldCount++
                InlineKind2.ITALIC -> italicCount++
                InlineKind2.CODE -> codeCount++
                InlineKind2.DEL -> delCount++
            }
            when (node.mark) {
                InlineMark2.INVALID -> invalidCount++
                InlineMark2.ASSUMED -> assumedCount++
                InlineMark2.CLAMPED -> clampedCount++
                InlineMark2.PLAIN -> Unit
            }
        }
    }

    private fun walk(nodes: List<InlineNode2>, fn: (InlineNode2) -> Unit) {
        for (node in nodes) {
            fn(node)
            walk(node.children, fn)
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): InlineFmtStats2 = InlineFmtStats2.snapshot(
        rounds = rounds,
        nodeCount = nodeCount,
        plainCount = plainCount,
        boldCount = boldCount,
        italicCount = italicCount,
        codeCount = codeCount,
        delCount = delCount,
        unclosedCount = unclosedCount,
        crossNestedCount = crossNestedCount,
        depthClampedCount = depthClampedCount,
        invalidCount = invalidCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
    )
}
