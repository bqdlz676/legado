package io.legado.app.core.a2.zone2

/**
 * 阅读时段四区：晨 / 昼 / 暮 / 夜。
 *
 * 分区口径按一日内分钟数落桶；夜跨零点的两段（21:00 后与 05:00 前）同归 NIGHT，
 * 上层展示再拼回昼夜连续段。
 */
enum class Zone {
    /** 晨：05:00–09:00。 */
    DAWN,

    /** 昼：09:00–17:00。 */
    DAY,

    /** 暮：17:00–21:00。 */
    DUSK,

    /** 夜：21:00–次日 05:00。 */
    NIGHT,
}

/**
 * 切分后的单个时段区间。
 *
 * @param zone 所属时段
 * @param startMinute 区间起点（含），一日内分钟数
 * @param endMinute 区间终点（不含），一日内分钟数
 * @param overlap 起点落在两区交界时刻：交界瞬间归后区，本区间吸收该重叠时刻
 * @param zeroLen 区间零长（起点等于终点）
 */
data class ZoneRegion(
    val zone: Zone,
    val startMinute: Int,
    val endMinute: Int,
    val overlap: Boolean = false,
    val zeroLen: Boolean = false,
)

/**
 * 切分结果：区间清单 + 零长与交界重叠计数。
 *
 * @param regions 按时序排列的区间；相邻同区已合并
 * @param zeroLenCount 零长区间次数
 * @param overlapCount 交界重叠被后区吸收的次数
 */
data class DivisionResult(
    val regions: List<ZoneRegion>,
    val zeroLenCount: Int,
    val overlapCount: Int,
)

/**
 * 阅读区间划分器：把一日内的分钟区间切成晨昼暮夜四区。
 *
 * 为什么边界时刻归后区：交界瞬间两侧都沾边，归前归后必须全仓一致；约定归后区，
 * 早间阅读从 09:00 整起算昼，避免同一分钟在晨、昼各记一次。
 */
object RegionDivider {

    /** 一日分钟数；外露常量避免各层各写魔数。 */
    const val MINUTES_PER_DAY: Int = 24 * 60

    /** 晨起点 05:00。 */
    const val DAWN_START: Int = 5 * 60

    /** 昼起点 09:00。 */
    const val DAY_START: Int = 9 * 60

    /** 暮起点 17:00。 */
    const val DUSK_START: Int = 17 * 60

    /** 夜起点 21:00。 */
    const val NIGHT_START: Int = 21 * 60

    /**
     * 把一个分钟时刻落到时段；等于交界时刻归后区。
     *
     * 越界时刻（负或 ≥1440）不落桶，由分配层判 unassigned，本函数只给合法时刻分类。
     */
    fun classify(minute: Int): Zone = when {
        minute < DAWN_START || minute >= NIGHT_START -> Zone.NIGHT
        minute < DAY_START -> Zone.DAWN
        minute < DUSK_START -> Zone.DAY
        else -> Zone.DUSK
    }

    /**
     * 把 [startMinute, endMinute) 区间按时段切开。
     *
     * 口径：
     * 1. 起点晚于终点，或起点等于终点 → 零长区间，记 zeroLen，返空清单；
     * 2. 区间先钳到 [0, 1440) 再切，越界部分不产生区间；
     * 3. 交界时刻归后区；区间起点正落在交界上的切片标 overlap；
     * 4. 相邻同区切片合并为一段，保持时序。
     */
    fun divide(startMinute: Int, endMinute: Int): DivisionResult {
        if (endMinute <= startMinute) {
            return DivisionResult(emptyList(), zeroLenCount = 1, overlapCount = 0)
        }

        val clippedStart = startMinute.coerceIn(0, MINUTES_PER_DAY)
        val clippedEnd = endMinute.coerceIn(0, MINUTES_PER_DAY)
        if (clippedEnd <= clippedStart) {
            return DivisionResult(emptyList(), zeroLenCount = 1, overlapCount = 0)
        }

        val boundaries = listOf(DAWN_START, DAY_START, DUSK_START, NIGHT_START)
        val slices = mutableListOf<ZoneRegion>()
        var cur = clippedStart
        for (boundary in boundaries) {
            if (boundary <= clippedStart || boundary >= clippedEnd) continue
            slices += slice(cur, boundary, overlap = cur == boundary)
            cur = boundary
        }
        slices += slice(cur, clippedEnd, overlap = cur == DAWN_START || cur == DAY_START || cur == DUSK_START || cur == NIGHT_START)

        val merged = mergeAdjacent(slices)
        val overlapCount = merged.count { it.overlap }
        return DivisionResult(regions = merged, zeroLenCount = 0, overlapCount = overlapCount)
    }

    private fun slice(start: Int, end: Int, overlap: Boolean): ZoneRegion =
        ZoneRegion(
            zone = classify(start),
            startMinute = start,
            endMinute = end,
            overlap = overlap,
            zeroLen = start == end,
        )

    /** 合并相邻同区切片：夜跨零点在一日视图里被两段边界切开，合起来才是完整夜段。 */
    private fun mergeAdjacent(slices: List<ZoneRegion>): List<ZoneRegion> {
        val out = mutableListOf<ZoneRegion>()
        for (slice in slices) {
            val last = out.lastOrNull()
            if (last != null && last.zone == slice.zone) {
                out[out.lastIndex] = last.copy(endMinute = slice.endMinute, overlap = last.overlap || slice.overlap)
            } else {
                out += slice
            }
        }
        return out
    }
}
