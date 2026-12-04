package io.legado.app.core.a2.zone2

/**
 * 时段画像只读快照：区间数、四项边界计数、各区占比。
 *
 * 为什么用不可变快照：计数在阅读链路里持续累加，直接暴露可变字段会让上层
 * 读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param regionCount 切分出的区间段数
 * @param splitCount 跨区记录条数
 * @param unassignedCount 无法归属记录条数
 * @param overlapCount 交界重叠被后区吸收次数
 * @param zeroLenCount 零长记录条数
 * @param zoneMinutes 各区归属分钟数（未命中区为 0）
 * @param zoneShare 各区占比（归属分钟 / 已归属总分钟）；无归属记 0
 */
data class ZoneStats(
    val regionCount: Int,
    val splitCount: Int,
    val unassignedCount: Int,
    val overlapCount: Int,
    val zeroLenCount: Int,
    val zoneMinutes: Map<Zone, Int>,
    val zoneShare: Map<Zone, Double>,
) {

    companion object {
        /** 空基线：计数归零，占比全 0，避免下游对 null 快照拆字段。 */
        val Empty: ZoneStats = ZoneStats(0, 0, 0, 0, 0, emptyMap(), emptyMap())
    }
}

/**
 * 时段画像装配器：划分结果与分配结果各取一口径，拼成一张对账快照。
 *
 * 区间数来自划分层，记录级计数来自分配层；本层不重判归属，只做归拢与占比换算，
 * 避免同一标记在两层各算一遍出现口径漂移。
 */
object ZoneStatsBuilder {

    /**
     * 由划分结果 [division] 与分配结果 [assignment] 生成画像。
     *
     * 占比分母为已归属总分钟；总分钟为 0 时各区占比记 0，不做除零。
     */
    fun build(division: DivisionResult, assignment: ZoneAssignment): ZoneStats {
        val total = assignment.zoneMinutes.values.sum()
        val share = if (total == 0) {
            assignment.zoneMinutes.mapValues { 0.0 }
        } else {
            assignment.zoneMinutes.mapValues { it.value.toDouble() / total }
        }
        return ZoneStats(
            regionCount = division.regions.size,
            splitCount = assignment.splitCount,
            unassignedCount = assignment.unassignedCount,
            overlapCount = assignment.overlapCount,
            zeroLenCount = assignment.zeroLenCount,
            zoneMinutes = assignment.zoneMinutes,
            zoneShare = share,
        )
    }
}
