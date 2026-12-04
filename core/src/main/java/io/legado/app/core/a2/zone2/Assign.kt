package io.legado.app.core.a2.zone2

/**
 * 一条阅读记录：一日内分钟区间 [startMinute, endMinute)。
 *
 * 为什么只存分钟区间而不存时刻：时段归属只关心日内钟点；跨天阅读的日界切分
 * 归上层会话层，本层不重复持有日历口径。
 *
 * @param startMinute 起点分钟（含）
 * @param endMinute 终点分钟（不含）
 */
data class ReadRecord(
    val startMinute: Int,
    val endMinute: Int,
)

/**
 * 分配结果：各区分钟数 + 四项边界计数 + 无法归属记录清单。
 *
 * @param zoneMinutes 各区归属分钟数；未出现的区记 0
 * @param splitCount 跨区记录条数（一条记录落到两个及以上时段）
 * @param unassignedCount 无法归属的记录条数
 * @param overlapCount 交界重叠被后区吸收的切片次数
 * @param zeroLenCount 零长记录条数
 * @param unassigned 无法归属的原始记录，供上层对账回源
 */
data class ZoneAssignment(
    val zoneMinutes: Map<Zone, Int>,
    val splitCount: Int,
    val unassignedCount: Int,
    val overlapCount: Int,
    val zeroLenCount: Int,
    val unassigned: List<ReadRecord>,
)

/**
 * 阅读记录分配器：把记录归到晨昼暮夜时段。
 *
 * 跨区记录按区间在各区的实际占比切开，分钟数按切片长度落桶；不整条塞进首个
 * 命中区——否则傍晚读到夜里的记录会把夜读时长全算成暮读，习惯画像漂移。
 */
object ZoneAssigner {

    /**
     * 把 [records] 逐条分配到时段。
     *
     * 口径：
     * 1. 起点为负、终点超 1440、或终点早于起点 → unassigned，不计分钟；
     * 2. 起点等于终点 → zeroLen，不计分钟；
     * 3. 合法记录按区间切片落桶；落到两个及以上时段标 split；
     * 4. 切片上的 overlap 标记累计到 [ZoneAssignment.overlapCount]。
     */
    fun assign(records: List<ReadRecord>): ZoneAssignment {
        val minutes = LinkedHashMap<Zone, Int>()
        var splitCount = 0
        var unassignedCount = 0
        var overlapCount = 0
        var zeroLenCount = 0
        val unassigned = mutableListOf<ReadRecord>()

        for (record in records) {
            if (record.startMinute < 0 ||
                record.endMinute > RegionDivider.MINUTES_PER_DAY ||
                record.endMinute < record.startMinute
            ) {
                unassignedCount++
                unassigned += record
                continue
            }
            if (record.startMinute == record.endMinute) {
                zeroLenCount++
                continue
            }

            val division = RegionDivider.divide(record.startMinute, record.endMinute)
            val zonesTouched = division.regions.map { it.zone }.distinct()
            if (zonesTouched.size > 1) splitCount++
            overlapCount += division.regions.count { it.overlap }
            for (region in division.regions) {
                val len = region.endMinute - region.startMinute
                minutes[region.zone] = minutes.getOrDefault(region.zone, 0) + len
            }
        }

        return ZoneAssignment(
            zoneMinutes = zonesWithZero(minutes),
            splitCount = splitCount,
            unassignedCount = unassignedCount,
            overlapCount = overlapCount,
            zeroLenCount = zeroLenCount,
            unassigned = unassigned,
        )
    }

    /** 未命中的区补 0：上层算占比时不必再判键缺失。 */
    private fun zonesWithZero(minutes: Map<Zone, Int>): Map<Zone, Int> {
        val out = LinkedHashMap<Zone, Int>()
        for (zone in Zone.entries) out[zone] = minutes.getOrDefault(zone, 0)
        return out
    }
}
