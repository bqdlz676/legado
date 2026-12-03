package io.legado.app.core.text.layout.selection

/**
 * 选区链路运行统计：命中次数、跨行选区数、跨页选区数、吸附次数。
 *
 * 〔记账口径〕计数与实现分离：命中、成型选区、吸附三个动作散在网格、边界、手柄三处，
 * 集中由本件收口，避免各模块自报口径漂移；对外只暴露只读快照，调试回执不得就地改计数。
 *
 * 〔跨行 / 跨页口径〕按归一化选区两端端点所属行 / 页比较：两端行号不同记一次跨行，
 * 页号不同记一次跨页；空选区不计，避免误触抬高中跨口径。
 */
class SelectionStats {

    private var _hits = 0
    private var _crossLineSelections = 0
    private var _crossPageSelections = 0
    private var _snaps = 0

    /** 触点命中次数（含字内与字间衰减命中）。 */
    val hits: Int get() = _hits

    /** 成型选区中跨行的条数。 */
    val crossLineSelections: Int get() = _crossLineSelections

    /** 成型选区中跨页的条数。 */
    val crossPageSelections: Int get() = _crossPageSelections

    /** 手柄吸附 / 钳制次数。 */
    val snaps: Int get() = _snaps

    /** 记录一次触点命中。 */
    fun recordHit() {
        _hits += 1
    }

    /** 记录一次手柄吸附。 */
    fun recordSnap() {
        _snaps += 1
    }

    /**
     * 记录一次成型选区：由调用方给出两端端点所属行 / 页序号。
     * 空选区直接返回，不计跨行跨页；同一选区只记一次，不按字重复记账。
     */
    fun recordSelection(
        range: SelectRange,
        startLine: Int,
        endLine: Int,
        startPage: Int,
        endPage: Int,
    ) {
        if (range.isEmpty) return
        if (startLine != endLine) _crossLineSelections += 1
        if (startPage != endPage) _crossPageSelections += 1
    }

    /** 只读快照，供回执 / 调试导出，四口径逐项对齐本类计数。 */
    fun snapshot(): SelectionStatsSnapshot =
        SelectionStatsSnapshot(
            hits = _hits,
            crossLineSelections = _crossLineSelections,
            crossPageSelections = _crossPageSelections,
            snaps = _snaps,
        )
}

/** 只读统计快照：四个口径与 [SelectionStats] 一一对应。 */
data class SelectionStatsSnapshot(
    val hits: Int,
    val crossLineSelections: Int,
    val crossPageSelections: Int,
    val snaps: Int,
)
