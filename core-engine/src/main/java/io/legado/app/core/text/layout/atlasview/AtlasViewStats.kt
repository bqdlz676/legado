package io.legado.app.core.text.layout.atlasview

/**
 * 图版视口记账：视口数、四类适配模式次数、各收口 / 记忆标记次数、平均与最大缩放级别。
 * 计数器只在本类内部累加，对外只暴露只读快照，回执不得就地改计数。
 *
 * 〔口径对齐〕invalid 汇总视口非法收口与缩放因子非法；assumed 只来自视口默认回落；
 * clamped 汇总视口平移收口、边界夹制与缩放级别钳制；centered / tooZoomed 来自边界收口；
 * focusClamped 来自焦点缩放；replaced / appended / evicted 来自记忆写入；hit / miss 来自记忆读取。
 */
class AtlasViewStats {

    private var _viewCount = 0
    private var _fitWidth = 0
    private var _fitHeight = 0
    private var _fitBoth = 0
    private var _fitFree = 0
    private var _invalid = 0
    private var _assumed = 0
    private var _clamped = 0
    private var _centered = 0
    private var _tooZoomed = 0
    private var _focusClamped = 0
    private var _replaced = 0
    private var _appended = 0
    private var _evicted = 0
    private var _hit = 0
    private var _miss = 0
    private var _scaleSum = 0.0
    private var _scaleMax = 0.0

    /** 记一笔视口：适配模式、视口级标记与缩放级别一并入账。 */
    fun recordView(view: ViewBox) {
        _viewCount += 1
        when (view.fitMode) {
            FitMode.FIT_WIDTH -> _fitWidth += 1
            FitMode.FIT_HEIGHT -> _fitHeight += 1
            FitMode.FIT_BOTH -> _fitBoth += 1
            FitMode.FREE -> _fitFree += 1
        }
        if (view.invalid) _invalid += 1
        if (view.assumed) _assumed += 1
        if (view.clamped) _clamped += 1
        _scaleSum += view.scale
        if (view.scale > _scaleMax) _scaleMax = view.scale
    }

    /** 记一笔边界收口：居中、超界压回与平移夹制入账。 */
    fun recordBound(result: BoundResult) {
        if (result.centered) _centered += 1
        if (result.tooZoomed) _tooZoomed += 1
        if (result.clamped) _clamped += 1
    }

    /** 记一笔焦点缩放：因子非法、级别钳制与焦点钳回入账。 */
    fun recordZoom(result: ZoomResult) {
        if (result.invalid) _invalid += 1
        if (result.clamped) _clamped += 1
        if (result.focusClamped) _focusClamped += 1
    }

    /** 记一笔记忆写入：覆盖、新增与淘汰入账。 */
    fun recordRemember(result: RememberResult) {
        if (result.replaced) _replaced += 1
        if (result.appended) _appended += 1
        if (result.evicted) _evicted += 1
    }

    /** 记一笔记忆读取：命中 / 未命中入账。 */
    fun recordRecall(hit: Boolean) {
        if (hit) _hit += 1 else _miss += 1
    }

    /** 只读快照，各口径逐项对齐本类计数。 */
    fun snapshot(): AtlasViewStatsSnapshot =
        AtlasViewStatsSnapshot(
            viewCount = _viewCount,
            fitWidth = _fitWidth,
            fitHeight = _fitHeight,
            fitBoth = _fitBoth,
            fitFree = _fitFree,
            invalid = _invalid,
            assumed = _assumed,
            clamped = _clamped,
            centered = _centered,
            tooZoomed = _tooZoomed,
            focusClamped = _focusClamped,
            replaced = _replaced,
            appended = _appended,
            evicted = _evicted,
            hit = _hit,
            miss = _miss,
            averageScale = if (_viewCount == 0) 0.0 else _scaleSum / _viewCount,
            maxScale = _scaleMax,
            zoomedBackCount = _tooZoomed,
        )

    companion object {

        /** 空统计：各次数归零，平均 / 最大级别为 0。 */
        val Empty: AtlasViewStatsSnapshot =
            AtlasViewStatsSnapshot(
                viewCount = 0,
                fitWidth = 0,
                fitHeight = 0,
                fitBoth = 0,
                fitFree = 0,
                invalid = 0,
                assumed = 0,
                clamped = 0,
                centered = 0,
                tooZoomed = 0,
                focusClamped = 0,
                replaced = 0,
                appended = 0,
                evicted = 0,
                hit = 0,
                miss = 0,
                averageScale = 0.0,
                maxScale = 0.0,
                zoomedBackCount = 0,
            )
    }
}

/**
 * 只读统计快照：口径与 [AtlasViewStats] 一一对应。
 *
 * @property viewCount 记录的视口条数。
 * @property fitWidth 按宽贴合次数。
 * @property fitHeight 按高贴合次数。
 * @property fitBoth 双向贴合次数。
 * @property fitFree 自由模式次数。
 * @property invalid 非法收口 / 因子非法次数。
 * @property assumed 走默认回落值次数。
 * @property clamped 平移 / 级别被钳制次数。
 * @property centered 内容不大于视口、平移归 0 次数。
 * @property tooZoomed 缩放超上界次数。
 * @property focusClamped 焦点越界钳回次数。
 * @property replaced 同图版覆盖旧记录次数。
 * @property appended 新图版入表次数。
 * @property evicted LRU 淘汰次数。
 * @property hit 记忆命中次数。
 * @property miss 记忆未命中次数。
 * @property averageScale 已记录视口平均缩放级别。
 * @property maxScale 已记录视口最大缩放级别。
 * @property zoomedBackCount 被压回上界次数，与 [tooZoomed] 同口径。
 */
data class AtlasViewStatsSnapshot(
    val viewCount: Int,
    val fitWidth: Int,
    val fitHeight: Int,
    val fitBoth: Int,
    val fitFree: Int,
    val invalid: Int,
    val assumed: Int,
    val clamped: Int,
    val centered: Int,
    val tooZoomed: Int,
    val focusClamped: Int,
    val replaced: Int,
    val appended: Int,
    val evicted: Int,
    val hit: Int,
    val miss: Int,
    val averageScale: Double,
    val maxScale: Double,
    val zoomedBackCount: Int,
)
