package io.legado.app.core.host.pinyingroup

/**
 * 分组调用统计（不可变：record 后返回新实例）。
 * 仅用整数计数；groupSum 累计各次分组产出的分组个数，供外层观察分组规模。
 */
data class PinyinGroupStats(
    val total: Int,
    val ready: Int,
    val degraded: Int,
    val empty: Int,
    val failed: Int,
    val groupSum: Int,
    val lastMs: Long
) {

    /** 按状态累加计数；Ready/Degraded 同时累计分组个数 */
    fun record(state: PinyinGroupState): PinyinGroupStats {
        return when (state) {
            is PinyinGroupState.Ready ->
                copy(
                    total = total + 1,
                    ready = ready + 1,
                    groupSum = groupSum + state.groupCount,
                    lastMs = state.nowMs
                )
            is PinyinGroupState.Degraded ->
                copy(
                    total = total + 1,
                    degraded = degraded + 1,
                    groupSum = groupSum + state.groupCount,
                    lastMs = state.nowMs
                )
            is PinyinGroupState.Empty ->
                copy(total = total + 1, empty = empty + 1, lastMs = state.nowMs)
            is PinyinGroupState.Failed ->
                copy(total = total + 1, failed = failed + 1, lastMs = state.nowMs)
        }
    }

    /** 完成有效分组（含降级）的批次 */
    val grouped: Int get() = ready + degraded

    companion object {
        /** 零值统计起点，不使用 null */
        val EMPTY: PinyinGroupStats = PinyinGroupStats(0, 0, 0, 0, 0, 0, 0L)
    }
}
