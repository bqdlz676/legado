package io.legado.app.core.text.layout.colcap

/**
 * 列容量折算统计的只读快照。
 *
 * 〔口径〕
 * - [columnCount] 记录容量折算趟次；四类格计数按格单位种类分别入账。
 * - 各标记次数只累计对应趟次：invalid / assumed / clamped（格与策略）、overflow（容量）、
 *   fits / cut / empty（适配）、minBound / ragged / skipped（均衡）。
 * - [averageCapacity] 只按有效容量趟次复算；[minCapacity] 为各趟最小容量；
 *   [maxRemainder] 为各趟最大剩余像素；[totalCutChars] 为适配被切字符累计（总数 − 可放数）。
 */
data class ColCapStatsSnapshot(
    val columnCount: Int,
    val fullCount: Int,
    val halfCount: Int,
    val smallCount: Int,
    val markCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val overflowCount: Int,
    val fitsCount: Int,
    val cutCount: Int,
    val emptyCount: Int,
    val minBoundCount: Int,
    val raggedCount: Int,
    val skippedCount: Int,
    val averageCapacity: Double,
    val minCapacity: Double,
    val maxRemainder: Double,
    val totalCutChars: Int,
)

/**
 * 列容量折算记账：格单位、容量结果、适配结果、均衡结果四路汇入单一计数器，
 * 对外只出只读快照，快照导出后不得就地改计数。
 */
class ColCapStats {

    private var _columnCount = 0
    private var _fullCount = 0
    private var _halfCount = 0
    private var _smallCount = 0
    private var _markCount = 0
    private var _invalidCount = 0
    private var _assumedCount = 0
    private var _clampedCount = 0
    private var _overflowCount = 0
    private var _fitsCount = 0
    private var _cutCount = 0
    private var _emptyCount = 0
    private var _minBoundCount = 0
    private var _raggedCount = 0
    private var _skippedCount = 0
    private var _capacitySum = 0.0
    private var _capacityCount = 0
    private var _minCapacity = 0.0
    private var _maxRemainder = 0.0
    private var _totalCutChars = 0

    /** 记一格：种类计数与脏值标记一并入账。 */
    fun record(cell: Cell) {
        when (cell.kind) {
            CellKind.FULL -> _fullCount += 1
            CellKind.HALF -> _halfCount += 1
            CellKind.SMALL -> _smallCount += 1
            CellKind.MARK -> _markCount += 1
            CellKind.UNKNOWN -> _fullCount += 1
        }
        if (cell.invalid) _invalidCount += 1
        if (cell.assumed) _assumedCount += 1
        if (cell.clamped) _clampedCount += 1
    }

    /** 记一趟容量折算：容量、剩余像素与溢出标记入账。 */
    fun record(result: CapacityResult) {
        _columnCount += 1
        if (result.invalid) _invalidCount += 1
        if (result.overflow) _overflowCount += 1
        if (!result.invalid) {
            _capacityCount += 1
            _capacitySum += result.capacity
            _minCapacity = if (_capacityCount == 1) result.capacity
            else minOf(_minCapacity, result.capacity)
            _maxRemainder = maxOf(_maxRemainder, result.remainderPx)
        }
    }

    /** 记一趟文本适配：成败、空文本、策略兜底与被切字符入账。 */
    fun record(result: FitResult) {
        if (result.fits) _fitsCount += 1
        if (result.cut) _cutCount += 1
        if (result.empty) _emptyCount += 1
        if (result.invalid) _invalidCount += 1
        if (result.assumed) _assumedCount += 1
        if (result.cut) _totalCutChars += (result.totalCodePoints - result.placeable)
    }

    /** 记一趟多列均衡：基准、不齐、空表与跳过列入账。 */
    fun record(result: BalanceResult) {
        if (result.minBound) _minBoundCount += 1
        if (result.ragged) _raggedCount += 1
        if (result.empty) _emptyCount += 1
        _skippedCount += result.skippedCount
    }

    /** 只读快照；无有效容量趟次时平均容量与最小容量归 0。 */
    fun snapshot(): ColCapStatsSnapshot {
        val average = if (_capacityCount == 0) 0.0 else _capacitySum / _capacityCount
        return ColCapStatsSnapshot(
            columnCount = _columnCount,
            fullCount = _fullCount,
            halfCount = _halfCount,
            smallCount = _smallCount,
            markCount = _markCount,
            invalidCount = _invalidCount,
            assumedCount = _assumedCount,
            clampedCount = _clampedCount,
            overflowCount = _overflowCount,
            fitsCount = _fitsCount,
            cutCount = _cutCount,
            emptyCount = _emptyCount,
            minBoundCount = _minBoundCount,
            raggedCount = _raggedCount,
            skippedCount = _skippedCount,
            averageCapacity = average,
            minCapacity = _minCapacity,
            maxRemainder = _maxRemainder,
            totalCutChars = _totalCutChars,
        )
    }
}
