package io.legado.app.core.text.layout.inkpath

import kotlin.math.hypot

/**
 * 笔迹链路运行统计：原始 / 抽稀点数、八类留痕次数、平均笔宽、段长极值、收锋段数。
 *
 * 〔记账口径〕计数与实现分离：清洗、抽稀、拟合、笔宽四处的标记分散在各件，集中由本件
 * 收口，避免各件自报口径漂移；对外只暴露只读快照，调试回执不得就地改计数。
 */
class InkPathStats {

    private var _rawCount = 0
    private var _thinCount = 0
    private var _invalid = 0
    private var _clamped = 0
    private var _timeFixed = 0
    private var _collinear = 0
    private var _degenerate = 0
    private var _linear = 0
    private var _stalled = 0
    private var _tapered = 0
    private var _taperSegments = 0
    private var _widthSum = 0f
    private var _widthCount = 0
    private var _minSegmentLen: Float? = null
    private var _maxSegmentLen: Float? = null

    /**
     * 记一笔笔迹：把清洗、抽稀、拟合、笔宽四段结果一并入账。
     *
     * @param raw 原始触点列（记原始点数）。
     * @param cleaned 清洗结果：invalid / clamped / timeFixed 入账。
     * @param thinned 抽稀结果：抽稀点数、collinear、degenerate 入账。
     * @param spline 拟合结果：linear、控制点 clamped 入账。
     * @param widths 笔宽结果：stalled、宽度 clamped、tapered 入账；段长按抽稀点列复算。
     */
    fun record(
        raw: List<RawSample>,
        cleaned: SampleCleaned,
        thinned: ThinOut,
        spline: SplineOut,
        widths: WidthOut,
    ) {
        _rawCount += raw.size
        _thinCount += thinned.points.size
        // invalid 跨三段汇总：坐标 / 压感非法丢弃、距离阈值非法回落、基准宽非法回落。
        _invalid += cleaned.invalid + thinned.invalid + widths.invalid
        // clamped 跨三段汇总：压感钳制、控制点钳回、笔宽钳制。
        _clamped += cleaned.clamped + spline.clamped + widths.clamped
        _timeFixed += cleaned.timeFixed
        _collinear += thinned.collinear
        if (thinned.degenerate) {
            _degenerate += 1
        }
        _linear += spline.linear
        _stalled += widths.stalled
        _tapered += widths.tapered
        _taperSegments += widths.tapered
        for (width in widths.widths) {
            _widthSum += width
            _widthCount += 1
        }
        val anchors = thinned.points
        for (i in 0 until anchors.size - 1) {
            val len = hypot(anchors[i + 1].x - anchors[i].x, anchors[i + 1].y - anchors[i].y)
            _minSegmentLen = if (_minSegmentLen == null) len else minOf(_minSegmentLen!!, len)
            _maxSegmentLen = if (_maxSegmentLen == null) len else maxOf(_maxSegmentLen!!, len)
        }
    }

    /** 只读快照，各口径逐项对齐本类计数；无笔宽 / 无段长时对应极值为 null。 */
    fun snapshot(): InkPathStatsSnapshot = InkPathStatsSnapshot(
        rawCount = _rawCount,
        thinCount = _thinCount,
        invalid = _invalid,
        clamped = _clamped,
        timeFixed = _timeFixed,
        collinear = _collinear,
        degenerate = _degenerate,
        linear = _linear,
        stalled = _stalled,
        tapered = _tapered,
        avgWidth = if (_widthCount == 0) null else _widthSum / _widthCount,
        minSegmentLen = _minSegmentLen,
        maxSegmentLen = _maxSegmentLen,
        taperSegments = _taperSegments,
    )
}

/**
 * 只读统计快照。
 *
 * @property rawCount 原始触点总数。
 * @property thinCount 抽稀后保留锚点总数。
 * @property invalid 坐标 / 压感非有限丢弃点数 + 阈值非法回落次数。
 * @property clamped 压感钳制、控制点钳回、笔宽钳制三类次数之和。
 * @property timeFixed 时间戳兜底次数。
 * @property collinear 共线剔除点数。
 * @property degenerate 退化（抽稀后不足两点）笔数。
 * @property linear 直线退化段数。
 * @property stalled 速度为 0 段数。
 * @property tapered 收锋递减段数。
 * @property avgWidth 逐段笔宽平均；无段时为 null。
 * @property minSegmentLen 抽稀点列最短相邻段长；不足两点时为 null。
 * @property maxSegmentLen 抽稀点列最长相邻段长；不足两点时为 null。
 * @property taperSegments 收锋段数（与 tapered 同口径，单列供回执直读）。
 */
data class InkPathStatsSnapshot(
    val rawCount: Int,
    val thinCount: Int,
    val invalid: Int,
    val clamped: Int,
    val timeFixed: Int,
    val collinear: Int,
    val degenerate: Int,
    val linear: Int,
    val stalled: Int,
    val tapered: Int,
    val avgWidth: Float?,
    val minSegmentLen: Float?,
    val maxSegmentLen: Float?,
    val taperSegments: Int,
)
