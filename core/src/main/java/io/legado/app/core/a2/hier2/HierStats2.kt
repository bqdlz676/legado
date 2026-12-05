package io.legado.app.core.a2.hier2

/**
 * 编号层级画像只读快照。
 *
 * 为什么按体例分项计数：上层要对账「点分 / 顿号 / 括号 / 带圈 / 罗马各几条、
 * 修补几处、重复几处、最深层级多少」，混在一个节点总数里无法定位归一支路。
 *
 * @param rounds 解析轮次
 * @param nodeCount 节点总数
 * @param arabicCount 点分编号条数
 * @param dunCount 中文顿号条数
 * @param parenCount 括号中文条数
 * @param circledCount 带圈数字条数
 * @param romanCount 罗马数字条数
 * @param repairedCount 跳级修补条数
 * @param duplicateCount 重复编号条数
 * @param assumedCount 推定态条目数
 * @param clampedCount 钳制态条目数
 * @param invalidCount 非法态条目数
 * @param maxLevel 归一后最深层级
 */
data class HierStats2(
    val rounds: Int,
    val nodeCount: Int,
    val arabicCount: Int,
    val dunCount: Int,
    val parenCount: Int,
    val circledCount: Int,
    val romanCount: Int,
    val repairedCount: Int,
    val duplicateCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
    val maxLevel: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: HierStats2 = HierStats2(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            nodeCount: Int,
            arabicCount: Int,
            dunCount: Int,
            parenCount: Int,
            circledCount: Int,
            romanCount: Int,
            repairedCount: Int,
            duplicateCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
            maxLevel: Int,
        ): HierStats2 = HierStats2(
            rounds = rounds,
            nodeCount = nodeCount,
            arabicCount = arabicCount,
            dunCount = dunCount,
            parenCount = parenCount,
            circledCount = circledCount,
            romanCount = romanCount,
            repairedCount = repairedCount,
            duplicateCount = duplicateCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            maxLevel = maxLevel,
        )
    }
}

/**
 * 可变累加器：节点回执就地递增，取 [snapshot] 冻结一帧上报。
 */
class HierStats2Recorder {

    private var rounds = 0
    private var nodeCount = 0
    private var arabicCount = 0
    private var dunCount = 0
    private var parenCount = 0
    private var circledCount = 0
    private var romanCount = 0
    private var repairedCount = 0
    private var duplicateCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0
    private var maxLevel = 0

    /** 上报单个节点回执。 */
    fun recordNode(node: HierNode2) {
        rounds++
        nodeCount++
        when (node.kind) {
            HierKind2.ARABIC_DOT -> arabicCount++
            HierKind2.CHINESE_DUN -> dunCount++
            HierKind2.PAREN_CHINESE -> parenCount++
            HierKind2.CIRCLED -> circledCount++
            HierKind2.ROMAN -> romanCount++
            HierKind2.NONE -> Unit
        }
        if (node.repaired) repairedCount++
        if (node.duplicate) duplicateCount++
        when (node.mark) {
            Mark2.ASSUMED -> assumedCount++
            Mark2.CLAMPED -> clampedCount++
            Mark2.INVALID -> invalidCount++
            Mark2.PLAIN -> Unit
        }
        if (node.level > maxLevel) maxLevel = node.level
    }

    /** 上报一批节点回执。 */
    fun recordNodes(nodes: List<HierNode2>) {
        nodes.forEach { recordNode(it) }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): HierStats2 = HierStats2.snapshot(
        rounds = rounds,
        nodeCount = nodeCount,
        arabicCount = arabicCount,
        dunCount = dunCount,
        parenCount = parenCount,
        circledCount = circledCount,
        romanCount = romanCount,
        repairedCount = repairedCount,
        duplicateCount = duplicateCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
        maxLevel = maxLevel,
    )
}
