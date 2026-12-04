package io.legado.app.core.campaign.siege2

/**
 * 攻城画像只读快照。
 *
 * @param segmentCount 累计城墙分段数
 * @param ladderCount 梯长计算次数
 * @param invalidCount 非法参数次数（段数非法 / 仰角非法）
 * @param avgPartLength 平均段长；无记录时为 0，不除零
 */
data class SiegeStats(
    val segmentCount: Long,
    val ladderCount: Long,
    val invalidCount: Long,
    val avgPartLength: Double,
) {
    companion object {
        /** 空基线：四项归零，避免下游对 null 快照拆字段。 */
        val Empty: SiegeStats = SiegeStats(0, 0, 0, 0.0)
    }
}

/**
 * 攻城计数累加器：逐次上报城墙分段与梯长推算，快照冻结一帧。
 *
 * 为什么计数与求解器分件：求解器保持纯函数口径，统计由上层链路按需挂载，
 * 互不引用类型，三包可独立复用。
 */
class SiegeStatsRecorder {

    private var segmentCount = 0L
    private var ladderCount = 0L
    private var invalidCount = 0L
    private var partSum = 0.0
    private var partCount = 0L

    /** 上报一次城墙分段。 */
    fun recordWall(wall: WallOutcome) {
        segmentCount += wall.segmentCount.toLong()
        if (wall.invalid) invalidCount++
        partSum += wall.parts.fold(0.0) { acc, v -> acc + v }
        partCount += wall.parts.size.toLong()
    }

    /** 上报一次梯长推算。 */
    fun recordLadder(ladder: LadderOutcome) {
        ladderCount++
        if (ladder.invalid) invalidCount++
    }

    /** 取只读快照；平均段长按段数摊，零记录返 0。 */
    fun snapshot(): SiegeStats {
        val avg = if (partCount == 0L) 0.0 else partSum / partCount
        return SiegeStats(segmentCount, ladderCount, invalidCount, avg)
    }
}
