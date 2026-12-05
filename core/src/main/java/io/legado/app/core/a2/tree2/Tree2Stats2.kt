package io.legado.app.core.a2.tree2

/**
 * 目录树组装内核画像只读快照：建树轮次、路径条数、节点总数、四类边界计数与三态分桶。
 *
 * 为什么用不可变快照：建树在书架 / 目录链路持续累加，直接暴露可变字段会让上层
 * 读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param buildCalls 建树调用总轮次
 * @param pathCount 纳入建树的路径条目总数
 * @param nodeCount 入树节点总数（含自动补挂的中间目录）
 * @param duplicateCount 重复路径条数
 * @param invalidCount 非法条目条数（NUL / 空白段）
 * @param truncatedCount 越深度上限被截断的条目条数
 * @param assumedCount 推定态轮次（空列表）
 * @param clampedCount 截断态轮次
 * @param invalidMarkCount 含非法条目的轮次
 */
data class Tree2Stats2(
    val buildCalls: Long,
    val pathCount: Long,
    val nodeCount: Long,
    val duplicateCount: Long,
    val invalidCount: Long,
    val truncatedCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidMarkCount: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Tree2Stats2 = Tree2Stats2(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：建树回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；挂接与排序归 [Tree2] / [Tree2Order]。
 */
class Tree2Stats2Recorder {

    private var buildCalls = 0L
    private var pathCount = 0L
    private var nodeCount = 0L
    private var duplicate = 0L
    private var invalid = 0L
    private var truncated = 0L
    private var assumed = 0L
    private var clamped = 0L
    private var invalidMark = 0L

    /** 上报一次建树回执；路径条数按入参另行入账。 */
    fun record(result: Tree2Result) {
        buildCalls++
        nodeCount += result.nodeCount
        duplicate += result.duplicateCount
        invalid += result.invalidCount
        truncated += result.truncatedCount
        when (result.mark) {
            Tree2Mark.ASSUMED -> assumed++
            Tree2Mark.CLAMPED -> clamped++
            Tree2Mark.INVALID -> invalidMark++
            Tree2Mark.PLAIN -> Unit
        }
    }

    /** 上报本轮输入路径条数。 */
    fun recordPaths(count: Int) {
        pathCount += count
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Tree2Stats2 =
        Tree2Stats2(
            buildCalls = buildCalls,
            pathCount = pathCount,
            nodeCount = nodeCount,
            duplicateCount = duplicate,
            invalidCount = invalid,
            truncatedCount = truncated,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidMarkCount = invalidMark,
        )
}
