package io.legado.app.core.host.pulleyweight

/**
 * 排序统计件：累计排过的候选数、取回条数、档位分栏、最近口径与失败次数。
 * data class 不手写 equals/hashCode；Empty 为零档起点。
 */
data class PulleyweightStats(
    /** 累计排序请求数 */
    val ranked: Int = 0,

    /** 最近一次排序参与的候选数 */
    val lastItemCount: Int = 0,

    /** 最近一次取回的 TopK 条数 */
    val lastTopK: Int = 0,

    /** 最近一次使用的权重口径 */
    val lastMode: PulleyweightMode = PulleyweightMode.OutputFirst,

    /** 校验失败次数 */
    val failed: Int = 0,

    /** 累计优先取用档条目数 */
    val preferTotal: Int = 0,

    /** 累计可用档条目数 */
    val usableTotal: Int = 0,

    /** 累计暂缓档条目数 */
    val holdTotal: Int = 0,

    /** 最近一次全量总分均值 */
    val lastAverageScore: Double = 0.0
) {

    /** 快照：回显当前累计 */
    fun snapshot(): PulleyweightStats = this

    /**
     * 按一次排序状态追加累计。
     * Ready 时落候选数、取回条数与档位分栏；Failed 只加失败栏，不覆盖上次有效口径。
     */
    fun record(state: PulleyweightState): PulleyweightStats {
        return when (state) {
            is PulleyweightState.Ready -> recordReady(state)
            is PulleyweightState.Failed -> copy(ranked = ranked + 1, failed = failed + 1)
            PulleyweightState.Empty -> copy(ranked = ranked + 1)
            PulleyweightState.Degraded -> copy(ranked = ranked + 1)
        }
    }

    /**
     * 成功态落账：档位计数按本次结果分栏累加，均值与口径回显最近一次。
     */
    private fun recordReady(state: PulleyweightState.Ready): PulleyweightStats {
        val result = state.result
        return copy(
            ranked = ranked + 1,
            lastItemCount = result.all.size,
            lastTopK = result.top.size,
            lastMode = result.mode,
            preferTotal = preferTotal + result.preferCount,
            usableTotal = usableTotal + result.usableCount,
            holdTotal = holdTotal + result.holdCount,
            lastAverageScore = result.averageScore
        )
    }

    companion object {
        /** 零档起点 */
        val Empty = PulleyweightStats()
    }
}
