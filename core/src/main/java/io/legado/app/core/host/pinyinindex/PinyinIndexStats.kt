package io.legado.app.core.host.pinyinindex

/**
 * 索引调用统计（不可变：record 后返回新实例）。
 * 仅用整数计数，比率不落地为浮点；lastMs 记录最近一次调用的时间戳。
 */
data class PinyinIndexStats(
    val total: Int,
    val ready: Int,
    val degraded: Int,
    val empty: Int,
    val failed: Int,
    val lastMs: Long
) {

    /** 按状态累加计数，返回新的统计实例 */
    fun record(state: PinyinIndexState): PinyinIndexStats {
        return when (state) {
            is PinyinIndexState.Ready ->
                copy(total = total + 1, ready = ready + 1, lastMs = state.nowMs)
            is PinyinIndexState.Degraded ->
                copy(total = total + 1, degraded = degraded + 1, lastMs = state.nowMs)
            is PinyinIndexState.Empty ->
                copy(total = total + 1, empty = empty + 1, lastMs = state.nowMs)
            is PinyinIndexState.Failed ->
                copy(total = total + 1, failed = failed + 1, lastMs = state.nowMs)
        }
    }

    /** 已解析（含降级）条目数 */
    val resolved: Int get() = ready + degraded

    companion object {
        /** 零值统计起点，不使用 null */
        val EMPTY: PinyinIndexStats = PinyinIndexStats(0, 0, 0, 0, 0, 0L)
    }
}
