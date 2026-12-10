package io.legado.app.core.host.flattensettle

/**
 * 书页熨平后冷却判定（纯 JVM；时间一律由 nowMs/startMs 入参给出，不碰系统时钟）。
 * 可翻阈值固定 3000 毫秒；时刻为负或当前早于开始时刻判非法。
 */
class FlattenSettleHost {

    private val thresholdMs = 3000L

    /** 已冷却毫秒：当前时刻减开始时刻。 */
    fun cooledMsOf(nowMs: Long, startMs: Long): Long = nowMs - startMs

    /** 可翻判定：已冷却毫秒达到阈值即算可翻，含恰好达阈。 */
    fun flippableOf(cooledMs: Long): Boolean = cooledMs >= thresholdMs

    /** 剩余毫秒：已可翻记 0；未达阈记阈值减已冷却。 */
    fun remainMsOf(cooledMs: Long): Long =
        if (cooledMs >= thresholdMs) 0L else thresholdMs - cooledMs

    /**
     * 主判定：nowMs 或 startMs 为负，或 nowMs 早于 startMs → Failed；
     * startMs 为 0 → Empty；已达阈 → Ready；其余 → Degraded。
     * 先判时刻合法性再算冷却差，避免负毫秒或倒序时刻倒灌进阈值比较。
     */
    fun judge(nowMs: Long, startMs: Long): FlattenSettleModel {
        if (nowMs < 0L || startMs < 0L || nowMs < startMs) {
            return FlattenSettleModel(
                nowMs = nowMs,
                startMs = startMs,
                cooledMs = 0L,
                flippable = false,
                remainMs = 0L,
                state = FlattenSettleState.Failed,
            )
        }
        val cooled = cooledMsOf(nowMs, startMs)
        val flippable = flippableOf(cooled)
        val state = when {
            startMs == 0L -> FlattenSettleState.Empty
            flippable -> FlattenSettleState.Ready
            else -> FlattenSettleState.Degraded
        }
        return FlattenSettleModel(
            nowMs = nowMs,
            startMs = startMs,
            cooledMs = cooled,
            flippable = flippable,
            remainMs = remainMsOf(cooled),
            state = state,
        )
    }
}
