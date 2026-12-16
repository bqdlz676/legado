package io.legado.app.core.text.layout.measure

/**
 * 度量统计只读快照。
 *
 * 〔口径〕[invalidCount]/[clampedCount] 记规格脏值趟次，[narrowCount] 记窄屏趟次，
 * [blankCount]/[lonelyCount] 记行类计数，[okCount]/[ratioOffCount] 记达标 / 失衡趟次；
 * [averageChars]/[shortestChars]/[longestChars] 只按非空行复算，空行不压均字数；
 * [lineRatio] 取最近一趟规格行距比，[maxDeviation] 为跨趟累计最大偏离。
 */
data class MeasureStatsSnapshot(
    val lineCount: Int,
    val invalidCount: Int,
    val clampedCount: Int,
    val narrowCount: Int,
    val blankCount: Int,
    val lonelyCount: Int,
    val okCount: Int,
    val ratioOffCount: Int,
    val averageChars: Double,
    val shortestChars: Int,
    val longestChars: Int,
    val lineRatio: Double,
    val maxDeviation: Int,
)

/**
 * 度量统计记账：规格、区间、行裁决、排序结果四路汇入单一计数器，对外只出只读快照。
 *
 * 为什么集中记账：采集、裁决、排序三处各有入口，分散自报会让口径漂移；快照导出后不得就地改计数。
 */
class MeasureStats {

    private var _lineCount = 0
    private var _invalidCount = 0
    private var _clampedCount = 0
    private var _narrowCount = 0
    private var _blankCount = 0
    private var _lonelyCount = 0
    private var _okCount = 0
    private var _ratioOffCount = 0
    private var _nonBlankCount = 0
    private var _totalChars = 0
    private var _shortestChars = 0
    private var _longestChars = 0
    private var _maxDeviation = 0
    private var _lineRatio = 0.0

    /** 记录一趟度量：规格 / 区间 / 行裁决 / 排序结果一并入账。 */
    fun record(spec: MeasureSpec, range: CharRangeBand, audit: AuditResult, rank: RankResult) {
        _lineCount += audit.lines.size
        if (spec.invalid) _invalidCount += 1
        if (spec.clamped) _clampedCount += 1
        if (range.narrow) _narrowCount += 1
        _blankCount += audit.blankCount
        _lonelyCount += audit.lonelyCount
        if (rank.ok) _okCount += 1
        if (rank.ratioOff) _ratioOffCount += 1

        val nonBlank = audit.lines.filter { it.verdict != LineVerdict.BLANK }
        _nonBlankCount += nonBlank.size
        _totalChars += nonBlank.sumOf { it.charCount }
        for (line in nonBlank) {
            _shortestChars = if (_shortestChars == 0) line.charCount else minOf(_shortestChars, line.charCount)
            _longestChars = maxOf(_longestChars, line.charCount)
        }
        _maxDeviation = maxOf(_maxDeviation, audit.maxDeviation)
        _lineRatio = spec.lineRatio
    }

    /** 只读快照；无非空行时均字数与最短最长归 0。 */
    fun snapshot(): MeasureStatsSnapshot {
        val average = if (_nonBlankCount == 0) 0.0 else _totalChars.toDouble() / _nonBlankCount
        return MeasureStatsSnapshot(
            lineCount = _lineCount,
            invalidCount = _invalidCount,
            clampedCount = _clampedCount,
            narrowCount = _narrowCount,
            blankCount = _blankCount,
            lonelyCount = _lonelyCount,
            okCount = _okCount,
            ratioOffCount = _ratioOffCount,
            averageChars = average,
            shortestChars = _shortestChars,
            longestChars = _longestChars,
            lineRatio = _lineRatio,
            maxDeviation = _maxDeviation,
        )
    }
}
