package io.legado.app.core.text.layout.ruling

/**
 * 界行编排链路运行统计：规格数、界线总数、各留痕次数、线宽均值 / 最大、被压暗条数。
 *
 * 〔记账口径〕规格留痕归 recordSpec，去重归 recordRules，线宽 / 墨色归 recordWeight，
 * 明度差归 recordContrast；对外只暴露只读快照，调试回执不得就地改计数。
 * 〔压暗口径〕被压暗条数即 dominant 条数：建议明度已回给调用方，条数留痕供回执对账。
 */
class RulingStats {

    private var _specCount = 0
    private var _lineCount = 0
    private var _invalidCount = 0
    private var _assumedCount = 0
    private var _tooThickCount = 0
    private var _dedupCount = 0
    private var _halfPixelCount = 0
    private var _minWidthCount = 0
    private var _clampedCount = 0
    private var _fadedCount = 0
    private var _dominantCount = 0
    private var _darkenedCount = 0
    private var _widthSum = 0.0
    private var _widthCount = 0
    private var _maxWidth: Double = 0.0

    /** 记一份规格：规格数加一，按规格留痕累加。 */
    fun recordSpec(spec: GridSpec) {
        _specCount += 1
        if (spec.invalid) _invalidCount += 1
        if (spec.assumed) _assumedCount += 1
        if (spec.tooThick) _tooThickCount += 1
    }

    /** 记一次编排：界线总数按位置条数累加，去重次数累加。 */
    fun recordRules(rule: Rules.RulingRule) {
        _lineCount += rule.positions.size
        _dedupCount += rule.dedupCount
    }

    /** 记一条线宽 / 墨色结果：累加半像素、托底次数，维护线宽均值与最大。 */
    fun recordWeight(result: Weight.WeightResult) {
        if (result.halfPixel) _halfPixelCount += 1
        if (result.minWidth) _minWidthCount += 1
        _widthSum += result.lineWidthPx
        _widthCount += 1
        if (result.lineWidthPx > _maxWidth) _maxWidth = result.lineWidthPx
    }

    /** 记一次明度差复核：累加钳制、过淡、过浓次数；过浓即被压暗条数。 */
    fun recordContrast(result: Contrast.ContrastResult) {
        if (result.clamped) _clampedCount += 1
        if (result.faded) _fadedCount += 1
        if (result.dominant) {
            _dominantCount += 1
            _darkenedCount += 1
        }
    }

    /** 只读快照，各口径逐项对齐本类计数；无线宽记录时均值为 0。 */
    fun snapshot(): RulingStatsSnapshot =
        RulingStatsSnapshot(
            specCount = _specCount,
            lineCount = _lineCount,
            invalidCount = _invalidCount,
            assumedCount = _assumedCount,
            tooThickCount = _tooThickCount,
            dedupCount = _dedupCount,
            halfPixelCount = _halfPixelCount,
            minWidthCount = _minWidthCount,
            clampedCount = _clampedCount,
            fadedCount = _fadedCount,
            dominantCount = _dominantCount,
            avgLineWidthPx = if (_widthCount == 0) 0.0 else _widthSum / _widthCount,
            maxLineWidthPx = _maxWidth,
            darkenedCount = _darkenedCount,
        )

    companion object {
        /** 空统计：全部口径归零，线宽均值 / 最大为 0。 */
        val Empty: RulingStatsSnapshot =
            RulingStatsSnapshot(
                specCount = 0,
                lineCount = 0,
                invalidCount = 0,
                assumedCount = 0,
                tooThickCount = 0,
                dedupCount = 0,
                halfPixelCount = 0,
                minWidthCount = 0,
                clampedCount = 0,
                fadedCount = 0,
                dominantCount = 0,
                avgLineWidthPx = 0.0,
                maxLineWidthPx = 0.0,
                darkenedCount = 0,
            )
    }
}

/**
 * 只读统计快照：口径与 [RulingStats] 一一对应。
 *
 * @property specCount 已记规格份数。
 * @property lineCount 已出界线总条数。
 * @property invalidCount 规格含脏成分的份数。
 * @property assumedCount 线粗 / 步长回落默认档的次数。
 * @property tooThickCount 线粗超三成被压回的次数。
 * @property dedupCount 外框与步长倍数重合去重的条数。
 * @property halfPixelCount 厚度归到半像素格的条数。
 * @property minWidthCount 亚像素线被托底到 1px 的条数。
 * @property clampedCount 明度越界钳回的次数。
 * @property fadedCount 明度差过小判过淡的次数。
 * @property dominantCount 明度差过大判过浓的次数。
 * @property avgLineWidthPx 已记线宽均值；无记录为 0。
 * @property maxLineWidthPx 已记线宽最大值；无记录为 0。
 * @property darkenedCount 被压暗（过浓）条数，与 dominantCount 同口径。
 */
data class RulingStatsSnapshot(
    val specCount: Int,
    val lineCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val tooThickCount: Int,
    val dedupCount: Int,
    val halfPixelCount: Int,
    val minWidthCount: Int,
    val clampedCount: Int,
    val fadedCount: Int,
    val dominantCount: Int,
    val avgLineWidthPx: Double,
    val maxLineWidthPx: Double,
    val darkenedCount: Int,
)
