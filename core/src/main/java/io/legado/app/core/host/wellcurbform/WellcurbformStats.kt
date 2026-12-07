package io.legado.app.core.host.wellcurbform

/**
 * 折算统计件：只累计次数、井形/绳余分档与日提水总量，不保存入参明细。
 * data class 不手写 copy/equals/hashCode；Empty 为零档起点，snapshot 回显当前累计。
 */
data class WellcurbformStats(
    /** 累计接收的折算请求数 */
    val dispatched: Int = 0,

    /** 校验通过并出结果的次数 */
    val ready: Int = 0,

    /** 校验失败归码的次数 */
    val failed: Int = 0,

    /** 最近一次归因码，便于观测当前链路健康度 */
    val lastCode: WellcurbformCode = WellcurbformCode.Ok,

    /** 深井归类次数 */
    val deepCount: Int = 0,

    /** 常规井归类次数 */
    val standardCount: Int = 0,

    /** 浅阔井归类次数 */
    val wideCount: Int = 0,

    /** 绳余宽裕次数 */
    val ampleCount: Int = 0,

    /** 绳余紧张次数 */
    val tightCount: Int = 0,

    /** 累计日提水总量（升），按各次成功折算落账 */
    val totalDailyWaterL: Double = 0.0
) {

    /** 快照：返回自身，保证统计对象不可变语义下调用方拿到同一档累计 */
    fun snapshot(): WellcurbformStats = this

    /**
     * 按一次宿主状态追加累计。
     * 为什么分 ready/failed 两栏：上游只需失败率即可定位是入参脏还是折算链路坏。
     */
    fun record(state: WellcurbformState): WellcurbformStats {
        return when (state) {
            is WellcurbformState.Ready -> recordReady(state)
            is WellcurbformState.Failed -> copy(
                dispatched = dispatched + 1,
                failed = failed + 1,
                lastCode = state.code
            )
            WellcurbformState.Empty -> copy(dispatched = dispatched + 1)
            WellcurbformState.Degraded -> copy(dispatched = dispatched + 1)
        }
    }

    /**
     * 成功态分档落账：井形与绳余各归一栏，日提水总量累加。
     * 为什么累加在统计件而不是宿主：宿主保持无状态，汇总口径由统计件统一持有。
     */
    private fun recordReady(state: WellcurbformState.Ready): WellcurbformStats {
        val result = state.result
        val shapeDelta = when (result.shape) {
            WellcurbformShape.Deep -> copy(deepCount = deepCount + 1)
            WellcurbformShape.Standard -> copy(standardCount = standardCount + 1)
            WellcurbformShape.Wide -> copy(wideCount = wideCount + 1)
        }
        val marginDelta = when (result.marginGrade) {
            WellcurbformMargin.Ample -> shapeDelta.copy(ampleCount = ampleCount + 1)
            WellcurbformMargin.Tight -> shapeDelta.copy(tightCount = tightCount + 1)
        }
        return marginDelta.copy(
            dispatched = dispatched + 1,
            ready = ready + 1,
            lastCode = state.code,
            totalDailyWaterL = totalDailyWaterL + result.dailyWaterL
        )
    }

    companion object {
        /** 零档起点：尚未记录任何请求 */
        val Empty = WellcurbformStats()
    }
}
