package io.legado.app.core.host.bushelstep

/**
 * 五阶切分统计：逐阶计数、非法条目计数、阶位分布与最近落阶。
 *
 * 口径：非法条目不计入任何阶，但计入总数；通过率 = 落阶成功 / 总数。
 */
class BushelStepStats {

    private var total: Int = 0
    private var okCount: Int = 0
    private var invalidCount: Int = 0
    private val tierCount: MutableMap<Int, Int> = mutableMapOf()
    private val invalidCodeCount: MutableMap<Int, Int> = mutableMapOf()
    private var lastTierIndex: Int = -1
    private var boundaryCount: Int = 0

    /** 记录一条落阶结果。
     *  为什么阶计数只收成功条目：非法量值没有阶位，计入某阶会扭曲分布。 */
    fun record(result: BushelStepResult) {
        total += 1
        if (result.ok) {
            okCount += 1
            tierCount[result.tierIndex] = (tierCount[result.tierIndex] ?: 0) + 1
            lastTierIndex = result.tierIndex
            if (result.onBoundary) boundaryCount += 1
        } else {
            invalidCount += 1
            invalidCodeCount[result.code] = (invalidCodeCount[result.code] ?: 0) + 1
        }
    }

    /** 批量记录：逐条委托 [record]，口径一致。 */
    fun recordAll(results: List<BushelStepResult>) {
        results.forEach { record(it) }
    }

    /** 指定阶序号的计数；未出现回落 0。 */
    fun countOf(tierIndex: Int): Int {
        return tierCount[tierIndex] ?: 0
    }

    /** 指定错误码的非法条目数；未出现回落 0。 */
    fun invalidCountOf(code: Int): Int {
        return invalidCodeCount[code] ?: 0
    }

    /** 通过率：落阶成功 / 总数；空账回落 0.0。 */
    fun passRate(): Double {
        if (total == 0) return 0.0
        return okCount.toDouble() / total.toDouble()
    }

    /** 落阶最多的阶序号；空账回落 -1。 */
    fun dominantTierIndex(): Int {
        if (tierCount.isEmpty()) return -1
        return tierCount.entries.maxByOrNull { it.value }?.key ?: -1
    }

    /** 边界命中条数：压在阶边界上的落阶数量。 */
    fun boundaryHits(): Int = boundaryCount

    /** 非法率：非法条目 / 总数；空账回落 0.0。 */
    fun invalidRate(): Double {
        if (total == 0) return 0.0
        return invalidCount.toDouble() / total.toDouble()
    }

    /** 边界命中率：边界命中 / 落阶成功数；无成功条目回落 0.0。 */
    fun boundaryRatio(): Double {
        if (okCount == 0) return 0.0
        return boundaryCount.toDouble() / okCount.toDouble()
    }

    /** 主阶名：按主阶序号取阶名；空账回落空串。 */
    fun dominantTierLabel(): String {
        val idx = dominantTierIndex()
        val tier = BushelStepTier.byIndex(idx) ?: return ""
        return tier.label
    }

    /** 最近一次落阶序号；无记录回落 -1。 */
    fun lastTier(): Int = lastTierIndex

    /** 导出只读快照：阶分布与错误分布均复制为不可变 Map。 */
    fun snapshot(): BushelStepStatsSnapshot {
        return BushelStepStatsSnapshot(
            total = total,
            okCount = okCount,
            invalidCount = invalidCount,
            passRate = passRate(),
            tierDistribution = tierCount.toMap(),
            invalidDistribution = invalidCodeCount.toMap(),
            boundaryCount = boundaryCount,
            lastTierIndex = lastTierIndex
        )
    }

    /** 清空累计：复位计数、最近阶位与边界命中数。 */
    fun reset() {
        total = 0
        okCount = 0
        invalidCount = 0
        tierCount.clear()
        invalidCodeCount.clear()
        lastTierIndex = -1
        boundaryCount = 0
    }

    /** 合并另一统计：合计项相加，阶分布与错误分布按码累加，
     *  最近阶位取被合并对象的值（它在时间上更晚）。 */
    fun merge(other: BushelStepStats) {
        total += other.total
        okCount += other.okCount
        invalidCount += other.invalidCount
        boundaryCount += other.boundaryCount
        if (other.lastTierIndex >= 0) lastTierIndex = other.lastTierIndex
        other.tierCount.forEach { (idx, c) ->
            tierCount[idx] = (tierCount[idx] ?: 0) + c
        }
        other.invalidCodeCount.forEach { (code, c) ->
            invalidCodeCount[code] = (invalidCodeCount[code] ?: 0) + c
        }
    }
}

/** 统计只读快照：字段全部为 val。 */
data class BushelStepStatsSnapshot(
    val total: Int,
    val okCount: Int,
    val invalidCount: Int,
    val passRate: Double,
    val tierDistribution: Map<Int, Int>,
    val invalidDistribution: Map<Int, Int>,
    val boundaryCount: Int,
    val lastTierIndex: Int
) {
    /** 是否空账。 */
    fun isEmpty(): Boolean = total == 0

    /** 指定阶计数；快照外读取不回写内部状态。 */
    fun tierCount(tierIndex: Int): Int = tierDistribution[tierIndex] ?: 0
}
