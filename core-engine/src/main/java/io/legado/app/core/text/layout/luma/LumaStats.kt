package io.legado.app.core.text.layout.luma

/**
 * 灰度自洽链路运行统计：各状态次数、桶数、拉伸端点与跨度、中位亮度及其映射后亮度。
 *
 * 〔记账口径〕空 / 钳制 / 稀疏 / 无效 / 退化按各层调用分别累加；对外只暴露只读快照，
 * 调试回执不得就地改计数。端点、中位值以最后一次记录为准，供上层对账翻页间参数是否漂移。
 */
class LumaStats {

    private var _emptyCount = 0
    private var _clampedCount = 0
    private var _sparseCount = 0
    private var _invalidCount = 0
    private var _degenerateCount = 0
    private var _bins: Int? = null
    private var _low: Int? = null
    private var _high: Int? = null
    private var _span: Int? = null
    private var _median: Int? = null
    private var _mappedMedian: Int? = null

    /** 记录一次直方图构建；empty / invalid / clamped 各按标记累加。 */
    fun recordHistogram(hist: Histogram) {
        if (hist.empty) _emptyCount += 1
        if (hist.invalid) _invalidCount += 1
        if (hist.clamped) _clampedCount += 1
        _bins = hist.bins
    }

    /** 记录一次分位查询；empty / clamped / sparse 各按标记累加。 */
    fun recordPercentile(result: PercentileResult) {
        if (result.empty) _emptyCount += 1
        if (result.clamped) _clampedCount += 1
        if (result.sparse) _sparseCount += 1
    }

    /** 记录一次拉伸端点；状态计数累加，端点与跨度落快照。 */
    fun recordEnds(ends: StretchEnds) {
        if (ends.empty) _emptyCount += 1
        if (ends.invalid) _invalidCount += 1
        if (ends.clamped) _clampedCount += 1
        if (ends.sparse) _sparseCount += 1
        _low = ends.low
        _high = ends.high
        _span = ends.span
    }

    /** 记录一次映射结果；degenerate 累加。 */
    fun recordMapped(mapped: MappedLuma) {
        if (mapped.degenerate) _degenerateCount += 1
    }

    /** 落中位亮度与映射后中位亮度；二者同源，供中位对齐口径对账。 */
    fun setMedian(median: Int, mappedMedian: Int) {
        _median = median
        _mappedMedian = mappedMedian
    }

    /** 只读快照，口径与本类逐项对齐。 */
    fun snapshot(): LumaStatsSnapshot =
        LumaStatsSnapshot(
            emptyCount = _emptyCount,
            clampedCount = _clampedCount,
            sparseCount = _sparseCount,
            invalidCount = _invalidCount,
            degenerateCount = _degenerateCount,
            bins = _bins,
            low = _low,
            high = _high,
            span = _span,
            median = _median,
            mappedMedian = _mappedMedian,
        )

    companion object {
        /** 空统计：全部计数归零，取值字段为空。 */
        val Empty: LumaStatsSnapshot =
            LumaStatsSnapshot(
                emptyCount = 0,
                clampedCount = 0,
                sparseCount = 0,
                invalidCount = 0,
                degenerateCount = 0,
                bins = null,
                low = null,
                high = null,
                span = null,
                median = null,
                mappedMedian = null,
            )
    }
}

/**
 * 只读统计快照。
 *
 * @property emptyCount 空输入 / 空直方图次数。
 * @property clampedCount 越界钳制次数（样本、分位参数、端点保护边界各层合计）。
 * @property sparseCount 分布稀疏（跳空桶超上限）次数。
 * @property invalidCount 非法回落次数（桶数越界、保护区间非法、跨度过小）。
 * @property degenerateCount 端点退化（同点）映射次数。
 * @property bins 最后一次直方图桶数；无记录为 null。
 * @property low 拉伸下端点；无记录为 null。
 * @property high 拉伸上端点；无记录为 null。
 * @property span 端点跨度；无记录为 null。
 * @property median 中位亮度；无记录为 null。
 * @property mappedMedian 映射后中位亮度；无记录为 null。
 */
data class LumaStatsSnapshot(
    val emptyCount: Int,
    val clampedCount: Int,
    val sparseCount: Int,
    val invalidCount: Int,
    val degenerateCount: Int,
    val bins: Int?,
    val low: Int?,
    val high: Int?,
    val span: Int?,
    val median: Int?,
    val mappedMedian: Int?,
)
