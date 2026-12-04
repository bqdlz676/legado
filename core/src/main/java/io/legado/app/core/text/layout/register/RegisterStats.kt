package io.legado.app.core.text.layout.register

/**
 * 套印对位记账：标记与两版计数、各留痕口径次数、偏差距离均值 / 极值、错版数。
 * 计数器只在本类内部累加，对外只暴露只读快照；回执不就地改计数。
 */
class RegisterStats {

    private var _totalMarks = 0
    private var _blackMarks = 0
    private var _vermilionMarks = 0
    private var _invalid = 0
    private var _assumed = 0
    private var _clamped = 0
    private var _sizeDiff = 0
    private var _missing = 0
    private var _perfect = 0
    private var _aligned = 0
    private var _slight = 0
    private var _misprint = 0
    private var _capped = 0
    private var _noop = 0
    private var _distanceSum = 0.0
    private var _distanceCount = 0
    private var _maxDistance = 0.0

    /** 记一笔标记：分层计数并累加 invalid / assumed / clamped 留痕。 */
    fun recordMark(mark: PlateMark) {
        _totalMarks += 1
        when (mark.layer) {
            PlateLayer.BLACK -> _blackMarks += 1
            PlateLayer.VERMILION -> _vermilionMarks += 1
        }
        if (mark.invalid) _invalid += 1
        if (mark.assumed) _assumed += 1
        if (mark.clamped) _clamped += 1
    }

    /** 记一对对位：null 记 missing；否则记 sizeDiff / perfect 并累加距离。 */
    fun recordOffset(offset: PairOffset?) {
        if (offset == null) {
            _missing += 1
            return
        }
        if (offset.sizeDiff) _sizeDiff += 1
        if (offset.perfect) _perfect += 1
        _distanceSum += offset.distance
        _distanceCount += 1
        if (offset.distance > _maxDistance) _maxDistance = offset.distance
    }

    /** 记一笔容差判定：分档计数，misprint 即错版标记数。 */
    fun recordTolerance(tolerance: RegisterTolerance) {
        when (tolerance.verdict) {
            RegisterVerdict.ALIGNED -> _aligned += 1
            RegisterVerdict.SLIGHT -> _slight += 1
            RegisterVerdict.MISPRINT -> _misprint += 1
        }
    }

    /** 记一笔修正：累加 capped / noop 留痕。 */
    fun recordCorrect(corrected: CorrectedMark) {
        if (corrected.capped) _capped += 1
        if (corrected.noop) _noop += 1
    }

    /** 只读快照：各口径逐项对齐本类计数。 */
    fun snapshot(): RegisterStatsSnapshot =
        RegisterStatsSnapshot(
            totalMarks = _totalMarks,
            blackMarks = _blackMarks,
            vermilionMarks = _vermilionMarks,
            invalid = _invalid,
            assumed = _assumed,
            clamped = _clamped,
            sizeDiff = _sizeDiff,
            missing = _missing,
            perfect = _perfect,
            aligned = _aligned,
            slight = _slight,
            misprint = _misprint,
            capped = _capped,
            noop = _noop,
            averageDistance = if (_distanceCount > 0) _distanceSum / _distanceCount else 0.0,
            maxDistance = _maxDistance,
            misprintMarks = _misprint,
        )

    companion object {

        /** 空统计：各计数归零，距离均值 / 极值为 0。 */
        val Empty: RegisterStatsSnapshot =
            RegisterStatsSnapshot(
                totalMarks = 0,
                blackMarks = 0,
                vermilionMarks = 0,
                invalid = 0,
                assumed = 0,
                clamped = 0,
                sizeDiff = 0,
                missing = 0,
                perfect = 0,
                aligned = 0,
                slight = 0,
                misprint = 0,
                capped = 0,
                noop = 0,
                averageDistance = 0.0,
                maxDistance = 0.0,
                misprintMarks = 0,
            )
    }
}

/**
 * 只读统计快照：口径与 [RegisterStats] 一一对应。
 *
 * @property totalMarks 已记账标记总数。
 * @property blackMarks 墨版标记数。
 * @property vermilionMarks 朱版标记数。
 * @property invalid 坏标记次数（无面积 / 坏坐标 / 层名未知）。
 * @property assumed 层名或坏参回落默认值次数。
 * @property clamped 坏坐标归 0 次数。
 * @property sizeDiff 两框宽高不一致次数。
 * @property missing 任一侧标记缺失 / 不可用次数。
 * @property perfect 距离为 0 的对位次数。
 * @property aligned 单档容差内次数。
 * @property slight 两档内轻微重影次数。
 * @property misprint 破两档错版次数（即错版标记数）。
 * @property capped 修正位移被最大位移压回次数。
 * @property noop 修正量为 0 次数。
 * @property averageDistance 已记对位平均欧氏距离（px）；无记录为 0。
 * @property maxDistance 已记对位最大欧氏距离（px）。
 * @property misprintMarks 错版标记数，口径同 [misprint]。
 */
data class RegisterStatsSnapshot(
    val totalMarks: Int,
    val blackMarks: Int,
    val vermilionMarks: Int,
    val invalid: Int,
    val assumed: Int,
    val clamped: Int,
    val sizeDiff: Int,
    val missing: Int,
    val perfect: Int,
    val aligned: Int,
    val slight: Int,
    val misprint: Int,
    val capped: Int,
    val noop: Int,
    val averageDistance: Double,
    val maxDistance: Double,
    val misprintMarks: Int,
)
