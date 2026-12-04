package io.legado.app.core.text.layout.readtime

/**
 * 阅读时长统计只读快照。
 *
 * @property estimateCount 参与估算的次数。
 * @property invalidCount 速度样本全被剔除的次数。
 * @property sparseCount 有效样本不足 3 条的次数。
 * @property assumedCount 推定速度（稀样或非法回落）的次数。
 * @property windowedCount 取近期窗口算中位数的次数。
 * @property outlierCount 高速离群被钳制的次数。
 * @property fallbackCount 走默认速度兜底的次数。
 * @property doneCount 剩余字数 ≤0、已读完的次数。
 * @property underMinuteCount 估时不足 1 分钟的次数。
 * @property longHaulCount 估时超 600 分钟的次数。
 * @property clampedCount 负分钟归 0 的次数。
 * @property trimmedCount 文案超字数上限被截断的次数。
 * @property averageSpeed 历次估算速度均值；无估算记 0.0。
 * @property averageMinutes 历次估时均值；无估算记 0.0。
 * @property minMinutes 历次估时最小值；无估算记 0.0。
 * @property maxMinutes 历次估时最大值；无估算记 0.0。
 * @property empty 尚无任何估算；各计数与均值均归零。
 */
data class ReadTimeStatsSnapshot(
    val estimateCount: Int,
    val invalidCount: Int,
    val sparseCount: Int,
    val assumedCount: Int,
    val windowedCount: Int,
    val outlierCount: Int,
    val fallbackCount: Int,
    val doneCount: Int,
    val underMinuteCount: Int,
    val longHaulCount: Int,
    val clampedCount: Int,
    val trimmedCount: Int,
    val averageSpeed: Double,
    val averageMinutes: Double,
    val minMinutes: Double,
    val maxMinutes: Double,
    val empty: Boolean,
)

/**
 * 阅读时长记账器：速度、剩余时长、文案三处回执的标记集中收口，对外只出只读快照。
 *
 * 为什么统计与裁决分离：估算、兜底、人话化分属三件，分散自报会让口径漂移；
 * 单一计数器出快照，调试回执与上层展示同源取数，不得就地回改计数。
 */
class ReadTimeStats {

    private var _estimateCount = 0
    private var _invalid = 0
    private var _sparse = 0
    private var _assumed = 0
    private var _windowed = 0
    private var _outlier = 0
    private var _fallback = 0
    private var _done = 0
    private var _underMinute = 0
    private var _longHaul = 0
    private var _clamped = 0
    private var _trimmed = 0

    private var _speedSum = 0.0
    private var _speedCount = 0L
    private var _minutesSum = 0.0
    private var _minutesCount = 0L
    private var _minMinutes = 0.0
    private var _maxMinutes = 0.0
    private var _hasMinutes = false

    /** 记一次完整估算；[format] 可空，未走人话化时不计 clamped/trimmed。 */
    fun recordEstimate(speed: SpeedResult, remain: RemainResult, format: FormatResult? = null) {
        _estimateCount += 1

        if (speed.invalid) _invalid += 1
        if (speed.sparse) _sparse += 1
        if (speed.assumed) _assumed += 1
        if (speed.windowed) _windowed += 1
        if (speed.outlier) _outlier += 1

        if (remain.fallback) _fallback += 1
        if (remain.done) _done += 1
        if (remain.underMinute) _underMinute += 1
        if (remain.longHaul) _longHaul += 1

        if (format != null) {
            if (format.clamped) _clamped += 1
            if (format.trimmed) _trimmed += 1
        }

        _speedSum += speed.speed
        _speedCount += 1
        _minutesSum += remain.minutes
        _minutesCount += 1
        if (!_hasMinutes) {
            _minMinutes = remain.minutes
            _maxMinutes = remain.minutes
            _hasMinutes = true
        } else {
            if (remain.minutes < _minMinutes) _minMinutes = remain.minutes
            if (remain.minutes > _maxMinutes) _maxMinutes = remain.minutes
        }
    }

    /** 记一次默认速度解析；兜底口径并入 fallback 计数。 */
    fun recordDefault(default: DefaultResult) {
        if (default.fallback) _fallback += 1
    }

    /** 出只读快照；无估算时均值与极值均 0、empty 为真。 */
    fun snapshot(): ReadTimeStatsSnapshot {
        val averageSpeed = if (_speedCount > 0) _speedSum / _speedCount else 0.0
        val averageMinutes = if (_minutesCount > 0) _minutesSum / _minutesCount else 0.0
        return ReadTimeStatsSnapshot(
            estimateCount = _estimateCount,
            invalidCount = _invalid,
            sparseCount = _sparse,
            assumedCount = _assumed,
            windowedCount = _windowed,
            outlierCount = _outlier,
            fallbackCount = _fallback,
            doneCount = _done,
            underMinuteCount = _underMinute,
            longHaulCount = _longHaul,
            clampedCount = _clamped,
            trimmedCount = _trimmed,
            averageSpeed = averageSpeed,
            averageMinutes = averageMinutes,
            minMinutes = if (_hasMinutes) _minMinutes else 0.0,
            maxMinutes = if (_hasMinutes) _maxMinutes else 0.0,
            empty = _estimateCount == 0,
        )
    }

    companion object {
        /** 空快照：全部计数与均值归零，empty 为真。 */
        val EMPTY: ReadTimeStatsSnapshot = ReadTimeStatsSnapshot(
            estimateCount = 0,
            invalidCount = 0,
            sparseCount = 0,
            assumedCount = 0,
            windowedCount = 0,
            outlierCount = 0,
            fallbackCount = 0,
            doneCount = 0,
            underMinuteCount = 0,
            longHaulCount = 0,
            clampedCount = 0,
            trimmedCount = 0,
            averageSpeed = 0.0,
            averageMinutes = 0.0,
            minMinutes = 0.0,
            maxMinutes = 0.0,
            empty = true,
        )
    }
}
