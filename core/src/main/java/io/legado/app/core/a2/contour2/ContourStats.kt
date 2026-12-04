package io.legado.app.core.a2.contour2

/**
 * 等高线画像只读快照。
 *
 * @param levelCount 出现过的不同层号数量
 * @param closedCount 闭合环条数
 * @param openCount 开放折线条数
 * @param totalLength 全部折线长度合计；按格点间步数计，闭合环补回首尾一步
 * @param avgSegmentLength 平均单条折线长度；无折线为 0，不除零
 */
data class ContourStats(
    val levelCount: Long,
    val closedCount: Long,
    val openCount: Long,
    val totalLength: Double,
    val avgSegmentLength: Double,
) {

    companion object {
        /** 空基线：计数归零、长度取 0，避免下游对 null 快照拆字段。 */
        val Empty: ContourStats = ContourStats(0, 0, 0, 0.0, 0.0)
    }
}

/**
 * 等高线统计可变累加器：折线就地上报，取 [snapshot] 冻结一帧。
 * 连通与闭合判定归 [Trace]，本层只数层数、条数并累计长度。
 */
class ContourStatsRecorder {

    private val levels = HashSet<Int>()
    private var closedCount = 0L
    private var openCount = 0L
    private var segmentCount = 0L
    private var totalLength = 0.0

    /** 上报一条 [segment] 及其所在层号 [level]。 */
    fun record(segment: Segment, level: Int) {
        segmentCount++
        levels.add(level)
        if (segment.closed) closedCount++ else openCount++
        totalLength += segmentLength(segment)
    }

    private fun segmentLength(segment: Segment): Double {
        val points = segment.points
        if (points.isEmpty()) return 0.0
        val steps = points.size - 1
        // 闭合环首尾相接，补回最后一段；开放折线断点不补。
        return if (segment.closed) (steps + 1).toDouble() else steps.toDouble()
    }

    /** 取当前计数只读快照；平均长度按条数摊，无折线返 0 不除零。 */
    fun snapshot(): ContourStats {
        val avg = if (segmentCount == 0L) 0.0 else totalLength / segmentCount
        return ContourStats(
            levelCount = levels.size.toLong(),
            closedCount = closedCount,
            openCount = openCount,
            totalLength = totalLength,
            avgSegmentLength = avg,
        )
    }
}
