package io.legado.app.core.host.pinyinmatch

/**
 * 匹配调用统计（不可变：record 后返回新实例）。
 * 仅用整数计数；hit/miss 针对 Ready 态命中分支分别累加。
 */
data class PinyinMatchStats(
    val total: Int,
    val hit: Int,
    val miss: Int,
    val degraded: Int,
    val empty: Int,
    val failed: Int,
    val lastMs: Long
) {

    /** 按状态与命中分支累加计数，返回新的统计实例 */
    fun record(state: PinyinMatchState): PinyinMatchStats {
        return when (state) {
            is PinyinMatchState.Ready ->
                if (state.hit) {
                    copy(total = total + 1, hit = hit + 1, lastMs = state.nowMs)
                } else {
                    copy(total = total + 1, miss = miss + 1, lastMs = state.nowMs)
                }
            is PinyinMatchState.Degraded ->
                copy(total = total + 1, degraded = degraded + 1, lastMs = state.nowMs)
            is PinyinMatchState.Empty ->
                copy(total = total + 1, empty = empty + 1, lastMs = state.nowMs)
            is PinyinMatchState.Failed ->
                copy(total = total + 1, failed = failed + 1, lastMs = state.nowMs)
        }
    }

    /** 完成有效判定（含命中与未命中）的条目数 */
    val judged: Int get() = hit + miss

    companion object {
        /** 零值统计起点，不使用 null */
        val EMPTY: PinyinMatchStats = PinyinMatchStats(0, 0, 0, 0, 0, 0, 0L)
    }
}
