package io.legado.app.core.host.ttsrate

import io.legado.app.core.host.ttsrate.RateContext
import io.legado.app.core.host.ttsrate.RateEvent
import io.legado.app.core.host.ttsrate.RateMark
import io.legado.app.core.host.ttsrate.RateStage
import io.legado.app.core.host.ttsrate.RateState
import kotlin.math.roundToInt

/**
 * 语速换算状态机迁移器（纯 JVM，可单测；不读系统钟）。
 * 档位线性映射到引擎倍率；越界夹紧到上下界；倍率结果保留一位小数。
 */
class TtsrateHost {

    /** 当前快照（不可变，外部只读）。 */
    var state: RateState = RateState(
        rate = 0.0,
        dial = 0,
        clamped = false,
        loaded = false,
        lastEventMs = 0L,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: RateStage = RateStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RateMark = RateMark.EMPTY
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TtsrateStats = TtsrateStats.Empty
        private set

    /** 换算上下文；未载入前用默认口径占位。 */
    private var context: RateContext = RateContext(0, 100, 0.5, 3.0)

    /** 事件入口。 */
    fun dispatch(event: RateEvent): RateState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RateEvent.LoadContext -> onLoadContext(event.minDial, event.maxDial, event.minRate, event.maxRate)
            is RateEvent.Convert -> onConvert(event.dial, event.nowMs)
            RateEvent.Reset -> onReset()
        }
    }

    private fun onLoadContext(
        minDial: Int,
        maxDial: Int,
        minRate: Double,
        maxRate: Double,
    ): RateState {
        if (!minRate.isFinite() || !maxRate.isFinite() || minDial >= maxDial || minRate >= maxRate) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = RateMark.INVALID
            lastHint = "invalid-context"
            stage = RateStage.Failed
            reason = "dial and rate bounds must be ordered low to high"
            return state
        }
        context = RateContext(minDial, maxDial, minRate, maxRate)
        state = state.copy(loaded = true)
        reason = null
        lastMark = RateMark.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    private fun onConvert(dial: Int, nowMs: Long): RateState {
        if (!state.loaded) {
            lastMark = RateMark.EMPTY
            lastHint = "no-context"
            state = state.copy(dial = dial, lastEventMs = nowMs)
            return state
        }
        val low = dial < context.minDial
        val high = dial > context.maxDial
        val clamped = low || high
        val effective = dial.coerceIn(context.minDial, context.maxDial)
        val span = (context.maxDial - context.minDial).toDouble()
        val fraction = (effective - context.minDial).toDouble() / span
        val raw = context.minRate + fraction * (context.maxRate - context.minRate)
        val rate = roundToOne(raw)
        stats = stats.copy(finishedCount = stats.finishedCount + 1)
        if (clamped) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        state = state.copy(rate = rate, dial = effective, clamped = clamped, lastEventMs = nowMs)
        reason = null
        lastMark = when {
            low -> RateMark.CLAMPED_LOW
            high -> RateMark.CLAMPED_HIGH
            else -> RateMark.PLAIN
        }
        lastHint = if (clamped) "dial-clamped" else null
        refreshStage()
        return state
    }

    /** 倍率保留一位小数。 */
    private fun roundToOne(value: Double): Double =
        (value * 10).roundToInt() / 10.0

    private fun onReset(): RateState {
        state = RateState(rate = 0.0, dial = 0, clamped = false, loaded = false, lastEventMs = 0L)
        context = RateContext(0, 100, 0.5, 3.0)
        stage = RateStage.Empty
        reason = null
        lastMark = RateMark.EMPTY
        lastHint = null
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == RateStage.Failed) return
        stage = when {
            !state.loaded -> RateStage.Empty
            stats.clampedCount > 0 -> RateStage.Degraded
            else -> RateStage.Ready
        }
    }
}
