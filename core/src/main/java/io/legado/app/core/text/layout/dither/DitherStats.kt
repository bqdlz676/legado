package io.legado.app.core.text.layout.dither

/**
 * 抖动链路运行统计：标记次数、矩阵阶数、量化色阶、平均抖动量、被开启区域数。
 *
 * 〔记账口径〕invalid / clamped / unknown / seam / seamless 五类标记分别累加，
 * 与各裁决结果的状态一一对应；对外只暴露只读快照，调试回执不得就地改计数。
 * 〔均值口径〕平均抖动量按已记录的量化调用求算术均值；无记录为 null，不补 0 掩盖空链路。
 */
class DitherStats {

    private var _invalidCount = 0
    private var _clampedCount = 0
    private var _unknownCount = 0
    private var _seamCount = 0
    private var _seamlessCount = 0
    private var _lastMatrixOrder: Int? = null
    private var _lastLevels: Int? = null
    private var _ditherSum = 0.0
    private var _ditherCount = 0
    private var _enabledRegionCount = 0

    /** 记录一次矩阵生成：累计非法 / 钳制标记，记下生效阶数。 */
    fun recordMatrix(result: BayerResult) {
        if (result.invalid) _invalidCount += 1
        if (result.clamped) _clampedCount += 1
        _lastMatrixOrder = result.order
    }

    /** 记录一次量化：累计非法 / 钳制标记，记色阶并累加抖动量。 */
    fun recordQuantize(result: QuantizeResult) {
        if (result.invalid) _invalidCount += 1
        if (result.clamped) _clampedCount += 1
        _lastLevels = result.levels
        _ditherSum += result.ditherAmount
        _ditherCount += 1
    }

    /** 记录一次区域裁决：未知区域计数，被开启区域累加。 */
    fun recordGate(result: GateResult) {
        if (result.status == GateStatus.UNKNOWN) _unknownCount += 1
        if (result.enabled) _enabledRegionCount += 1
    }

    /** 记录一次接缝校验：seam / seamless 分别计数。 */
    fun recordSeam(result: SeamResult) {
        when (result.status) {
            SeamStatus.SEAM -> _seamCount += 1
            SeamStatus.SEAMLESS -> _seamlessCount += 1
        }
    }

    /** 只读快照，各口径逐项对齐本类计数。 */
    fun snapshot(): DitherStatsSnapshot =
        DitherStatsSnapshot(
            invalidCount = _invalidCount,
            clampedCount = _clampedCount,
            unknownCount = _unknownCount,
            seamCount = _seamCount,
            seamlessCount = _seamlessCount,
            lastMatrixOrder = _lastMatrixOrder,
            lastLevels = _lastLevels,
            avgDitherAmount = if (_ditherCount == 0) null else _ditherSum / _ditherCount,
            enabledRegionCount = _enabledRegionCount,
        )

    companion object {
        /** 空统计：全部标记归零，阶数 / 色阶 / 均值为空，开启区域为 0。 */
        val Empty: DitherStatsSnapshot =
            DitherStatsSnapshot(
                invalidCount = 0,
                clampedCount = 0,
                unknownCount = 0,
                seamCount = 0,
                seamlessCount = 0,
                lastMatrixOrder = null,
                lastLevels = null,
                avgDitherAmount = null,
                enabledRegionCount = 0,
            )
    }
}

/**
 * 只读统计快照：口径与 [DitherStats] 一一对应。
 *
 * @property invalidCount 非法矩阵 / 非法色阶次数。
 * @property clampedCount 阶数 / 阈值 / 强度被钳制次数。
 * @property unknownCount 未识别区域次数。
 * @property seamCount 接缝不连续矩阵次数。
 * @property seamlessCount 接缝连续矩阵次数。
 * @property lastMatrixOrder 最近一次记录的矩阵阶数；无记录为 null。
 * @property lastLevels 最近一次记录的量化色阶；无记录为 null。
 * @property avgDitherAmount 已记录量化调用的平均抖动量；无记录为 null。
 * @property enabledRegionCount 被裁决开启抖动的区域次数。
 */
data class DitherStatsSnapshot(
    val invalidCount: Int,
    val clampedCount: Int,
    val unknownCount: Int,
    val seamCount: Int,
    val seamlessCount: Int,
    val lastMatrixOrder: Int?,
    val lastLevels: Int?,
    val avgDitherAmount: Double?,
    val enabledRegionCount: Int,
)
