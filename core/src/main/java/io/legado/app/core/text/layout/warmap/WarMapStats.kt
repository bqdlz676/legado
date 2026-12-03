package io.legado.app.core.text.layout.warmap

import kotlin.math.max

/**
 * 军图要素一趟统计口径快照（不可变）。
 *
 * @property curvePoints 已记录曲线采样点总数。
 * @property arrowValid 有效箭头数（两翼已出）。
 * @property clampedCount 各件参数被钳回默认值的次数。
 * @property thinnedCount 曲线超点数上限被抽稀的次数。
 * @property invalidCount 箭头方向失效次数。
 * @property piledCount 旗标顺移上限用尽仍冲突的次数。
 * @property degenerateCount 多边形点数不足 3 的次数。
 * @property shiftedFlags 被纵向顺移的旗标数。
 * @property maxShiftDistance 最大纵向顺移距离（px）；无顺移记 0。
 */
data class WarMapStatsSnapshot(
    val curvePoints: Int,
    val arrowValid: Int,
    val clampedCount: Int,
    val thinnedCount: Int,
    val invalidCount: Int,
    val piledCount: Int,
    val degenerateCount: Int,
    val shiftedFlags: Int,
    val maxShiftDistance: Double,
)

/**
 * 军图要素计数器：逐次喂入曲线 / 箭头 / 避让 / 点包含结论，出与输入逐项对账的快照。
 *
 * 〔记账口径〕五类标记分开记账；快照与内部计数脱钩，后续累加不改已出快照。
 * 〔顺移口径〕最大顺移距离跨多趟取最大，不累加。
 */
class WarMapStats {

    private var _curvePoints = 0
    private var _arrowValid = 0
    private var _clamped = 0
    private var _thinned = 0
    private var _invalid = 0
    private var _piled = 0
    private var _degenerate = 0
    private var _shifted = 0
    private var _maxShift = 0.0

    /** 记录一条曲线：累计点数；钳制计入 clamped，抽稀计入 thinned。 */
    fun recordCurve(sample: CurveSample) {
        _curvePoints += sample.points.size
        if (sample.clamped) _clamped += 1
        if (sample.thinned) _thinned += 1
    }

    /** 记录一个箭头：有效计入 arrowValid；失效计入 invalid；翼长钳制计入 clamped。 */
    fun recordArrow(arrow: ArrowResult) {
        if (arrow.valid) _arrowValid += 1
        if (arrow.invalid) _invalid += 1
        if (arrow.clamped) _clamped += 1
    }

    /** 记录一趟避让：累计 piled / 顺移旗标与最大顺移；轮次钳制计入 clamped。 */
    fun recordLayout(layout: LayoutResult) {
        _piled += layout.piledCount
        _shifted += layout.shiftedCount
        _maxShift = max(_maxShift, layout.maxShift)
        if (layout.clamped) _clamped += 1
    }

    /** 记录一次点包含：退化多边形计入 degenerate。 */
    fun recordContains(result: ContainsResult) {
        if (result.degenerate) _degenerate += 1
    }

    /** 只读快照；与内部计数脱钩。 */
    fun snapshot(): WarMapStatsSnapshot = WarMapStatsSnapshot(
        curvePoints = _curvePoints,
        arrowValid = _arrowValid,
        clampedCount = _clamped,
        thinnedCount = _thinned,
        invalidCount = _invalid,
        piledCount = _piled,
        degenerateCount = _degenerate,
        shiftedFlags = _shifted,
        maxShiftDistance = _maxShift,
    )
}
