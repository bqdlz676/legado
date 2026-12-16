package io.legado.app.core.text.layout.marginalia

/**
 * 留白与版心运行统计：页数、各收口留痕次数、平均版心占比、最小版心行数、被压缩页数。
 *
 * 〔记账口径〕计数与实现分离：比例校验、版心结算、覆写、批注落位四处分散落位，
 * 集中由本件收口，避免各模块自报口径漂移；对外只暴露只读快照，回执不得就地改计数。
 */
class MarginStats {

    private var _pages = 0
    private var _invalid = 0
    private var _squeezed = 0
    private var _edgeToEdge = 0
    private var _starved = 0
    private var _shrunk = 0
    private var _ignored = 0
    private var _noOverride = 0
    private var _fits = 0
    private var _shiftInner = 0
    private var _stackTop = 0

    private var _coreAreaSum = 0.0
    private var _pageAreaSum = 0.0
    private var _minCoreRows = Int.MAX_VALUE
    private var _compressedPages = 0

    /** 已结算页数。 */
    val pages: Int get() = _pages

    /** 记录一页的结算结果与各留痕标记。 */
    fun record(
        pageW: Float,
        pageH: Float,
        rect: CoreRect,
        ratio: MarginRatio,
        core: CoreResult,
        override: OverrideResult? = null,
        fit: AnnotableFit? = null,
        lineHeightPx: Float,
    ) {
        _pages += 1

        if (ratio.invalid) _invalid += 1
        if (ratio.squeezed) _squeezed += 1
        if (ratio.edgeToEdge) _edgeToEdge += 1
        if (core.starved) _starved += 1
        if (core.shrunk) _shrunk += 1

        if (override != null) {
            if (override.ignored) _ignored += 1
            if (override.noOverride) _noOverride += 1
        }
        when (fit) {
            AnnotableFit.FITS -> _fits += 1
            AnnotableFit.SHIFT_INNER -> _shiftInner += 1
            AnnotableFit.STACK_TOP -> _stackTop += 1
            null -> Unit
        }

        val pageArea = pageW * pageH
        if (pageArea > 0f) {
            _coreAreaSum += rect.area
            _pageAreaSum += pageArea
        }

        val rows = if (lineHeightPx > 0f) (rect.h / lineHeightPx).toInt() else 0
        if (rows < _minCoreRows) _minCoreRows = rows

        // 被压缩页：比例被上限压缩，或版心被挤瘦兜底，都计入压缩页数。
        if (ratio.squeezed || core.shrunk) _compressedPages += 1
    }

    /** 只读快照，供回执 / 调试导出，各口径逐项对齐本类计数。 */
    fun snapshot(): MarginStatsSnapshot =
        MarginStatsSnapshot(
            pages = _pages,
            invalid = _invalid,
            squeezed = _squeezed,
            edgeToEdge = _edgeToEdge,
            starved = _starved,
            shrunk = _shrunk,
            ignored = _ignored,
            noOverride = _noOverride,
            fits = _fits,
            shiftInner = _shiftInner,
            stackTop = _stackTop,
            avgCoreRatio = if (_pageAreaSum > 0.0) (_coreAreaSum / _pageAreaSum).coerceIn(0.0, 1.0) else 0.0,
            minCoreRows = if (_minCoreRows == Int.MAX_VALUE) 0 else _minCoreRows,
            compressedPages = _compressedPages,
        )
}

/**
 * 只读统计快照：各口径与 [MarginStats] 一一对应。
 *
 * @property pages 已结算页数。
 * @property invalid 比例非法回落默认的页数。
 * @property squeezed 比例超上限被等比压缩的页数。
 * @property edgeToEdge 全 0 满幅无留白的页数。
 * @property starved 版心小于最小可排门槛的页数。
 * @property shrunk 留白被挤瘦到刚好达标的页数。
 * @property ignored 存在被忽略手动项的页数。
 * @property noOverride 无有效覆写沿用默认的页数。
 * @property fits 批注排外侧的页数。
 * @property shiftInner 批注移内侧的页数。
 * @property stackTop 批注改排天头的页数。
 * @property avgCoreRatio 平均版心占比（0..1 小数）。
 * @property minCoreRows 记录中的最小版心行数。
 * @property compressedPages 被压缩页数（squeezed 或 shrunk）。
 */
data class MarginStatsSnapshot(
    val pages: Int,
    val invalid: Int,
    val squeezed: Int,
    val edgeToEdge: Int,
    val starved: Int,
    val shrunk: Int,
    val ignored: Int,
    val noOverride: Int,
    val fits: Int,
    val shiftInner: Int,
    val stackTop: Int,
    val avgCoreRatio: Double,
    val minCoreRows: Int,
    val compressedPages: Int,
)
