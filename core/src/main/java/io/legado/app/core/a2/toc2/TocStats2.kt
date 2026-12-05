package io.legado.app.core.a2.toc2

/**
 * 目录树画像只读快照。
 *
 * 为什么用不可变快照：计数在解析链路里持续累加，直接暴露可变字段会让上层读到
 * 半更新状态（比如根节点已加、深度还没算完）；取快照时刻冻结一帧，各项指标基于
 * 同一帧数字对账。
 *
 * @param rounds 建树轮次
 * @param lineCount 条目总数（含子节点）
 * @param rootCount 顶层节点数
 * @param maxDepth 历史最大深度
 * @param volumeCount 卷 / 部条目数
 * @param chapterCount 章 / 回条目数
 * @param sectionCount 节 / 集条目数
 * @param repairedJumpCount 跳变修补条目数
 * @param assumedCount 推定条目数
 * @param clampedCount 钳制条目数
 * @param invalidCount 非法条目数
 */
data class TocStats2(
    val rounds: Int,
    val lineCount: Int,
    val rootCount: Int,
    val maxDepth: Int,
    val volumeCount: Int,
    val chapterCount: Int,
    val sectionCount: Int,
    val repairedJumpCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: TocStats2 = TocStats2(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧；深度取传入值，不做隐式摊算。 */
        fun snapshot(
            rounds: Int,
            lineCount: Int,
            rootCount: Int,
            maxDepth: Int,
            volumeCount: Int,
            chapterCount: Int,
            sectionCount: Int,
            repairedJumpCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): TocStats2 = TocStats2(
            rounds = rounds,
            lineCount = lineCount,
            rootCount = rootCount,
            maxDepth = maxDepth,
            volumeCount = volumeCount,
            chapterCount = chapterCount,
            sectionCount = sectionCount,
            repairedJumpCount = repairedJumpCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：逐棵树就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么累加器与回执分离：上层可能连续喂多本书的目录，单棵回执里的计数不适合
 * 跨轮累计；累加器承接跨轮口径，回执只描述单棵树。
 */
class TocStats2Recorder {

    private var rounds = 0
    private var lineCount = 0
    private var rootCount = 0
    private var maxDepth = 0
    private var volumeCount = 0
    private var chapterCount = 0
    private var sectionCount = 0
    private var repairedJumpCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一棵建树回执，按节点遍历累计类别与规模。 */
    fun record(tree: TocTree2) {
        rounds++
        rootCount += tree.roots.size
        maxDepth = maxOf(maxDepth, tree.depth)
        repairedJumpCount += tree.repairedJumps
        assumedCount += tree.assumedCount
        clampedCount += tree.clampedCount
        invalidCount += tree.invalidCount
        for (root in tree.roots) {
            walkCount(root)
        }
    }

    private fun walkCount(node: TocNode2) {
        lineCount++
        when (node.kind) {
            HeadingKind2.VOLUME -> volumeCount++
            HeadingKind2.CHAPTER -> chapterCount++
            HeadingKind2.SECTION -> sectionCount++
            else -> Unit
        }
        for (child in node.children) {
            walkCount(child)
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): TocStats2 = TocStats2.snapshot(
        rounds = rounds,
        lineCount = lineCount,
        rootCount = rootCount,
        maxDepth = maxDepth,
        volumeCount = volumeCount,
        chapterCount = chapterCount,
        sectionCount = sectionCount,
        repairedJumpCount = repairedJumpCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
