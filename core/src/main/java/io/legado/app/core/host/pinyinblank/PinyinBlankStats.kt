package io.legado.app.core.host.pinyinblank

/**
 * 空态判定统计（不可变：record 后返回新实例）。
 * 仅用整数计数；三类空态分别累加，便于外层观察空态分布。
 */
data class PinyinBlankStats(
    val total: Int,
    val ready: Int,
    val degraded: Int,
    val entryEmpty: Int,
    val queryEmpty: Int,
    val noHit: Int,
    val failed: Int,
    val lastMs: Long
) {

    /** 按状态与空态类别累加计数，返回新的统计实例 */
    fun record(state: PinyinBlankState): PinyinBlankStats {
        return when (state) {
            is PinyinBlankState.Ready ->
                copy(total = total + 1, ready = ready + 1, lastMs = state.nowMs)
            is PinyinBlankState.Degraded ->
                copy(total = total + 1, degraded = degraded + 1, lastMs = state.nowMs)
            is PinyinBlankState.Empty ->
                when (state.kind) {
                    BlankKind.EntryEmpty ->
                        copy(total = total + 1, entryEmpty = entryEmpty + 1, lastMs = state.nowMs)
                    BlankKind.QueryEmpty ->
                        copy(total = total + 1, queryEmpty = queryEmpty + 1, lastMs = state.nowMs)
                    BlankKind.NoHit ->
                        copy(total = total + 1, noHit = noHit + 1, lastMs = state.nowMs)
                    BlankKind.None ->
                        copy(total = total + 1, lastMs = state.nowMs)
                }
            is PinyinBlankState.Failed ->
                copy(total = total + 1, failed = failed + 1, lastMs = state.nowMs)
        }
    }

    /** 三类空态合计次数 */
    val blankTotal: Int get() = entryEmpty + queryEmpty + noHit

    companion object {
        /** 零值统计起点，不使用 null */
        val EMPTY: PinyinBlankStats = PinyinBlankStats(0, 0, 0, 0, 0, 0, 0, 0L)
    }
}
