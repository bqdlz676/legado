package io.legado.app.core.text.layout.reflow

/**
 * 版式切换记账：切换次数、回落次数、章首降级次数、页码变化量。
 *
 * 为什么统计与保持逻辑分离：记账点只在 [record] 一处收口，避免切版链路各处自报口径；
 * 对外只暴露只读快照，调试回执不得就地改计数。页码变化量取「新页序 − 旧页序」，
 * 带符号累加与绝对值峰值分开记，便于区分整体前移/后移与单次最大跳动。
 */
class ReflowStats {

    private var _switches = 0
    private var _fellBack = 0
    private var _chapterOnly = 0
    private var _pageDeltaSum = 0
    private var _maxPageDelta = 0

    /** 切换总次数。 */
    val switches: Int get() = _switches

    /** 回落到段首的次数（行失效或段挪页两类成因合并记账）。 */
    val fellBack: Int get() = _fellBack

    /** 段落缺失退章首的次数。 */
    val chapterOnly: Int get() = _chapterOnly

    /** 页码差带符号累加（新页序 − 旧页序）。 */
    val pageDeltaSum: Int get() = _pageDeltaSum

    /** 单次页码差绝对值峰值。 */
    val maxPageDelta: Int get() = _maxPageDelta

    /** 记一次切换；[oldPage] 为旧版式页序，页码差 = 新页序 − 旧页序。 */
    fun record(result: ReflowResult, oldPage: Int) {
        _switches += 1
        if (result.fellBack) _fellBack += 1
        if (result.chapterOnly) _chapterOnly += 1
        val delta = result.locator.pageOrdinal - oldPage
        _pageDeltaSum += delta
        val absDelta = if (delta < 0) -delta else delta
        if (absDelta > _maxPageDelta) _maxPageDelta = absDelta
    }

    /** 只读快照：跨线程/回执带走当前计数，不保留对本记账类的可变引用。 */
    fun snapshot(): ReflowStatsSnapshot = ReflowStatsSnapshot(
        switches = _switches,
        fellBack = _fellBack,
        chapterOnly = _chapterOnly,
        pageDeltaSum = _pageDeltaSum,
        maxPageDelta = _maxPageDelta,
    )
}

/** 记账只读快照。 */
data class ReflowStatsSnapshot(
    val switches: Int,
    val fellBack: Int,
    val chapterOnly: Int,
    val pageDeltaSum: Int,
    val maxPageDelta: Int,
)
