package io.legado.app.core.host.warmstat

/**
 * 命中率统计宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机、无浮点）。
 *
 * 统计口径：
 * - 命中率千分比 = 命中数 * 1000 / 发起数，整数除法，结果夹紧到 [0, 1000]；
 * - 发起数为 0 时除零保护落 0，进 Empty 态，不做除法；
 * - 任一计数为负，或命中数大于发起数，按非法/矛盾处理进 Failed 态；
 * - 命中率达到 [WARMSTAT_THRESHOLD] 记达标，否则落 Degraded 态。
 */
class WarmstatHost {

    /** 当前统计只读快照（不可变，外部只读）。 */
    var state: WarmstatState = WarmstatState(0, 0, 0, 0, WARMSTAT_THRESHOLD, false, "")
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: WarmstatStage = WarmstatStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WarmstatMark = WarmstatMark.PLAIN
        private set

    /** 最近一次注入的时间戳；不读系统钟。 */
    var lastNowMs: Long = 0L
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WarmstatStats = WarmstatStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: WarmstatEvent): WarmstatState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WarmstatEvent.Sample -> onSample(event.preheated, event.hit, event.issued, event.nowMs)
            WarmstatEvent.Reset -> onReset()
        }
    }

    private fun onSample(preheated: Int, hit: Int, issued: Int, nowMs: Long): WarmstatState {
        lastNowMs = nowMs
        if (preheated < 0 || hit < 0 || issued < 0) {
            stage = WarmstatStage.Failed
            reason = "计数为负：preheated=$preheated hit=$hit issued=$issued"
            lastMark = WarmstatMark.INVALID
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            state = WarmstatState(preheated, hit, issued, 0, WARMSTAT_THRESHOLD, false, reason)
            return state
        }
        if (hit > issued) {
            stage = WarmstatStage.Failed
            reason = "命中数大于发起数：hit=$hit issued=$issued"
            lastMark = WarmstatMark.INVALID
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            state = WarmstatState(preheated, hit, issued, 0, WARMSTAT_THRESHOLD, false, reason)
            return state
        }
        if (issued == 0) {
            stage = WarmstatStage.Empty
            reason = "发起数为零，命中率除零保护落 0"
            lastMark = WarmstatMark.ZERO
            stats = stats.copy(zeroCount = stats.zeroCount + 1)
            state = WarmstatState(preheated, hit, issued, 0, WARMSTAT_THRESHOLD, false, reason)
            return state
        }
        val rawRate = hit * WARMSTAT_MAX_RATE / issued
        val rate = rawRate.coerceIn(0, WARMSTAT_MAX_RATE)
        val qualified = rate >= WARMSTAT_THRESHOLD
        reason = if (qualified) "" else "命中率未达阈值：rate=$rate threshold=$WARMSTAT_THRESHOLD"
        stage = if (qualified) WarmstatStage.Ready else WarmstatStage.Degraded
        lastMark = if (qualified) WarmstatMark.PLAIN else WarmstatMark.BELOW
        stats = if (qualified) {
            stats.copy(qualifiedCount = stats.qualifiedCount + 1)
        } else {
            stats.copy(belowCount = stats.belowCount + 1, degradedCount = stats.degradedCount + 1)
        }
        state = WarmstatState(
            preheated = preheated,
            hit = hit,
            issued = issued,
            ratePerMille = rate,
            threshold = WARMSTAT_THRESHOLD,
            qualified = qualified,
            reason = reason,
        )
        return state
    }

    private fun onReset(): WarmstatState {
        stage = WarmstatStage.Empty
        reason = ""
        lastMark = WarmstatMark.PLAIN
        lastNowMs = 0L
        state = WarmstatState(0, 0, 0, 0, WARMSTAT_THRESHOLD, false, "")
        return state
    }
}
