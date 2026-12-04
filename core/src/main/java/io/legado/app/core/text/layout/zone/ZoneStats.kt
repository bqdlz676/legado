package io.legado.app.core.text.layout.zone

/**
 * 卷帙分区记账：分区数、区域总数、七类留痕次数、平均 / 最窄区域宽、被承接页数。
 * 计数器只在本类内部累加，对外暴露只读快照；回执不得就地改计数。
 *
 * 〔记账口径〕invalid 来自规格回落、版心超页兜底、分区退回整块；assumed 来自类别 / 栏数
 * 代填；clamped 来自负边距钳制；tooNarrow 来自窄版心；squeezed 来自窄区域；fresh / carried
 * 来自跨页承接裁决。平均宽按全部入账区域求均值，最窄宽取入账区域最小值；无区域时记 0，不除零。
 */
class ZoneStats {

    private var _sections = 0
    private var _regionCount = 0
    private var _invalid = 0
    private var _assumed = 0
    private var _clamped = 0
    private var _tooNarrow = 0
    private var _squeezed = 0
    private var _fresh = 0
    private var _carried = 0
    private var _carriedPages = 0
    private var _widthSum = 0
    private var _narrowest = -1

    /** 入账一个部分：分区数 +1，留痕按规格标记累加。 */
    fun recordSection(section: Section) {
        _sections += 1
        if (section.invalid) _invalid += 1
        if (section.assumed) _assumed += 1
    }

    /** 入账一个版心：钳制 / 窄版心 / 非法兜底按标记累加。 */
    fun recordFrame(frame: Frame) {
        if (frame.invalid) _invalid += 1
        if (frame.clamped) _clamped += 1
        if (frame.tooNarrow) _tooNarrow += 1
    }

    /** 入账一组区域：区域总数累加，窄区域逐个计数，宽值入均值与最窄对账。 */
    fun recordRegions(set: RegionSet) {
        _regionCount += set.regions.size
        if (set.invalid) _invalid += 1
        for (region in set.regions) {
            if (region.squeezed) _squeezed += 1
            _widthSum += region.widthPx
            if (_narrowest < 0 || region.widthPx < _narrowest) _narrowest = region.widthPx
        }
    }

    /** 入账一次跨页承接：fresh / carried 计数，承接页（非 fresh）计入被承接页数。 */
    fun recordSpan(result: SpanResult) {
        if (result.fresh) _fresh += 1
        if (result.carried) _carried += 1
        if (result.continued) _carriedPages += 1
    }

    /** 只读快照，各口径逐项对齐本类计数。 */
    fun snapshot(): ZoneStatsSnapshot =
        ZoneStatsSnapshot(
            sections = _sections,
            regionCount = _regionCount,
            invalid = _invalid,
            assumed = _assumed,
            clamped = _clamped,
            tooNarrow = _tooNarrow,
            squeezed = _squeezed,
            fresh = _fresh,
            carried = _carried,
            avgRegionWidth = if (_regionCount > 0) _widthSum.toDouble() / _regionCount else 0.0,
            narrowestRegionWidth = if (_narrowest >= 0) _narrowest else 0,
            carriedPages = _carriedPages,
        )

    companion object {

        /** 空统计：全部计数归零，宽值为 0。 */
        val Empty: ZoneStatsSnapshot =
            ZoneStatsSnapshot(
                sections = 0,
                regionCount = 0,
                invalid = 0,
                assumed = 0,
                clamped = 0,
                tooNarrow = 0,
                squeezed = 0,
                fresh = 0,
                carried = 0,
                avgRegionWidth = 0.0,
                narrowestRegionWidth = 0,
                carriedPages = 0,
            )
    }
}

/**
 * 只读统计快照：口径与 [ZoneStats] 一一对应。
 *
 * @property sections 入账部分数。
 * @property regionCount 入账区域总数。
 * @property invalid 非法回落 / 兜底次数。
 * @property assumed 类别或栏数被代填默认值次数。
 * @property clamped 负边距钳制次数。
 * @property tooNarrow 窄版心（宽或高低于下限）次数。
 * @property squeezed 窄区域个数。
 * @property fresh 无残余新起排次数。
 * @property carried 整区下移次数。
 * @property avgRegionWidth 平均区域宽（px）。
 * @property narrowestRegionWidth 最窄区域宽（px）。
 * @property carriedPages 被承接页数（非 fresh 的承接次数）。
 */
data class ZoneStatsSnapshot(
    val sections: Int,
    val regionCount: Int,
    val invalid: Int,
    val assumed: Int,
    val clamped: Int,
    val tooNarrow: Int,
    val squeezed: Int,
    val fresh: Int,
    val carried: Int,
    val avgRegionWidth: Double,
    val narrowestRegionWidth: Int,
    val carriedPages: Int,
)
