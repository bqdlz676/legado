package io.legado.app.core.text.layout.breath

/**
 * 呼吸收放统计只读快照（不可变）。
 *
 * @property pageCount 累计页数。
 * @property denseCount / normalCount / airyCount 三档密度各自次数。
 * @property invalidCount 四层判 invalid 的合计次数（密度 / 字距 / 行距 / 残余）。
 * @property assumedCount 阈值逆序回落默认的次数。
 * @property clampedCount 基准缝越界钳回的次数。
 * @property tightenedCount / loosenedCount / steadyCount 行距落档三标记次数。
 * @property starvationCount 残余均摊托底下限的次数。
 * @property overdrawnCount 负残余归 0 的次数。
 * @property avgGapPx 平均字距；无字距样本为 0。
 * @property avgLinePx 平均行距；无行距样本为 0。
 * @property maxCompensationPx 最大单行回补量绝对值 px；无样本为 0。
 */
data class BreathStatsSnapshot(
    val pageCount: Int,
    val denseCount: Int,
    val normalCount: Int,
    val airyCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val tightenedCount: Int,
    val loosenedCount: Int,
    val steadyCount: Int,
    val starvationCount: Int,
    val overdrawnCount: Int,
    val avgGapPx: Double,
    val avgLinePx: Double,
    val maxCompensationPx: Double,
)

/**
 * 呼吸收放统计记账。
 *
 * 为什么统计与裁决分离：密度、字距、行距、残余各有产出入口，分散自报会让口径漂移；
 * 单一计数器集中收口，对外只暴露只读快照，调试与回执不得就地改计数。
 */
class BreathStats {

    private var _pageCount = 0
    private var _denseCount = 0
    private var _normalCount = 0
    private var _airyCount = 0
    private var _invalidCount = 0
    private var _assumedCount = 0
    private var _clampedCount = 0
    private var _tightenedCount = 0
    private var _loosenedCount = 0
    private var _steadyCount = 0
    private var _starvationCount = 0
    private var _overdrawnCount = 0
    private var _totalGapPx = 0.0
    private var _gapSamples = 0
    private var _totalLinePx = 0.0
    private var _lineSamples = 0
    private var _maxCompensationPx = 0.0

    /** 记录一页。 */
    fun recordPage() {
        _pageCount += 1
    }

    /** 记录一条密度估计：分档计数 + invalid / assumed 留痕。 */
    fun recordDensity(result: DensityResult) {
        when (result.tier) {
            DensityTier.DENSE -> _denseCount += 1
            DensityTier.NORMAL -> _normalCount += 1
            DensityTier.AIRY -> _airyCount += 1
        }
        if (result.invalid) _invalidCount += 1
        if (result.assumed) _assumedCount += 1
    }

    /** 记录一条字距结果：累计缝宽 + invalid / clamped 留痕。 */
    fun recordTracking(result: TrackingResult) {
        _totalGapPx += result.gapPx
        _gapSamples += 1
        if (result.invalid) _invalidCount += 1
        if (result.clamped) _clampedCount += 1
    }

    /** 记录一条行距承接：累计行高 + 落档标记 + 最大回补量。 */
    fun recordLeading(result: LeadingResult) {
        _totalLinePx += result.linePx
        _lineSamples += 1
        when (result.mark) {
            LeadingMark.TIGHTENED -> _tightenedCount += 1
            LeadingMark.LOOSENED -> _loosenedCount += 1
            LeadingMark.STEADY -> _steadyCount += 1
        }
        if (result.invalid) _invalidCount += 1
        if (result.compensationPx > _maxCompensationPx) {
            _maxCompensationPx = result.compensationPx
        }
    }

    /** 记录一条残余承接：starvation / overdrawn / invalid 留痕。 */
    fun recordCarry(result: CarryResult) {
        if (result.starvation) _starvationCount += 1
        if (result.overdrawn) _overdrawnCount += 1
        if (result.invalid) _invalidCount += 1
    }

    /** 只读快照；平均量在无样本时记 0，不除零。 */
    fun snapshot(): BreathStatsSnapshot = BreathStatsSnapshot(
        pageCount = _pageCount,
        denseCount = _denseCount,
        normalCount = _normalCount,
        airyCount = _airyCount,
        invalidCount = _invalidCount,
        assumedCount = _assumedCount,
        clampedCount = _clampedCount,
        tightenedCount = _tightenedCount,
        loosenedCount = _loosenedCount,
        steadyCount = _steadyCount,
        starvationCount = _starvationCount,
        overdrawnCount = _overdrawnCount,
        avgGapPx = if (_gapSamples == 0) 0.0 else _totalGapPx / _gapSamples,
        avgLinePx = if (_lineSamples == 0) 0.0 else _totalLinePx / _lineSamples,
        maxCompensationPx = _maxCompensationPx,
    )
}
