package io.legado.app.core.text.layout.campaign

/**
 * 战役行军统计只读快照。
 *
 * @property marchCount 记录的行军段数。
 * @property invalidCount 兵员无效或天数 ≤0 的段数。
 * @property assumedCount 走推定口径的段数。
 * @property clampedCount 输入越界被钳的段数。
 * @property stalledCount 累计停进天数。
 * @property supplyOutCount 曾断粮的段数。
 * @property disbandedCount 士气归零解散的段数。
 * @property days 累计推演天数。
 * @property totalKm 累计里程。
 * @property averageKmPerDay 总里程 / 总推演天数；无推演记 0。
 * @property supplyOutDay 最近一次断粮日序号；无则 -1。
 * @property disbandedDay 最近一次解散日序号；无则 -1。
 * @property empty 尚无任何记录；计数、里程与序号均归零。
 */
data class CampaignStatsSnapshot(
    val marchCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val stalledCount: Int,
    val supplyOutCount: Int,
    val disbandedCount: Int,
    val days: Int,
    val totalKm: Double,
    val averageKmPerDay: Double,
    val supplyOutDay: Int,
    val disbandedDay: Int,
    val empty: Boolean,
)

/**
 * 行军记账器：各段回执的标记与里程集中收口，对外只出只读快照。
 *
 * 为什么统计与推演分离：逐日循环出回执、记账器聚口径，分散自报会让标记计数漂移；
 * 快照与内部计数脱钩，后续累加不改已出快照。
 */
class CampaignStats {

    private var _marchCount = 0
    private var _invalid = 0
    private var _assumed = 0
    private var _clamped = 0
    private var _stalled = 0
    private var _supplyOut = 0
    private var _disbanded = 0
    private var _days = 0
    private var _totalKm = 0.0
    private var _supplyOutDay = -1
    private var _disbandedDay = -1

    /** 记一段行军回执；不改入参。 */
    fun record(result: MarchResult) {
        _marchCount += 1
        if (result.invalid) _invalid += 1
        if (result.assumed) _assumed += 1
        if (result.clamped) _clamped += 1
        _stalled += result.stalledCount
        if (result.supplyOut) _supplyOut += 1
        if (result.disbanded) _disbanded += 1
        _days += result.days
        _totalKm += result.totalKm
        if (result.supplyOutDay >= 0) _supplyOutDay = result.supplyOutDay
        if (result.disbandedDay >= 0) _disbandedDay = result.disbandedDay
    }

    /** 出只读快照；无记录时里程与均值归零、序号 -1、empty 为真。 */
    fun snapshot(): CampaignStatsSnapshot {
        val average = if (_days > 0) _totalKm / _days else 0.0
        return CampaignStatsSnapshot(
            marchCount = _marchCount,
            invalidCount = _invalid,
            assumedCount = _assumed,
            clampedCount = _clamped,
            stalledCount = _stalled,
            supplyOutCount = _supplyOut,
            disbandedCount = _disbanded,
            days = _days,
            totalKm = _totalKm,
            averageKmPerDay = average,
            supplyOutDay = _supplyOutDay,
            disbandedDay = _disbandedDay,
            empty = _marchCount == 0,
        )
    }

    companion object {
        /** 空快照：全部计数与里程归零，序号 -1，empty 为真。 */
        val EMPTY: CampaignStatsSnapshot = CampaignStatsSnapshot(
            marchCount = 0,
            invalidCount = 0,
            assumedCount = 0,
            clampedCount = 0,
            stalledCount = 0,
            supplyOutCount = 0,
            disbandedCount = 0,
            days = 0,
            totalKm = 0.0,
            averageKmPerDay = 0.0,
            supplyOutDay = -1,
            disbandedDay = -1,
            empty = true,
        )
    }
}
