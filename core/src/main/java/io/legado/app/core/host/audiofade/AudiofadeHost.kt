package io.legado.app.core.host.audiofade

import io.legado.app.core.host.audiofade.FadeEnvelope
import io.legado.app.core.host.audiofade.FadeEvent
import io.legado.app.core.host.audiofade.FadeMark
import io.legado.app.core.host.audiofade.FadeStage
import io.legado.app.core.host.audiofade.FadeState

/**
 * 淡入淡出包络状态机迁移器（纯 JVM，可单测；不读系统钟）。
 * 包络须满足 inStart ≤ inEnd ≤ outStart ≤ outEnd；取样增益淡入 0→1000、保持 1000、淡出 1000→0；
 * 时刻落在整段包络之外夹紧到 0。
 */
class AudiofadeHost {

    /** 当前快照（不可变，外部只读）。 */
    var state: FadeState = FadeState(gain = 0, configured = false)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: FadeStage = FadeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FadeMark = FadeMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: AudiofadeStats = AudiofadeStats.Empty
        private set

    private var envelope: FadeEnvelope? = null

    /** 事件入口：定义包络、取样增益、复位统一在此分派到私有迁移，外部不直接改内部包络，保证包络顺序与增益口径收口一处。 */
    fun dispatch(event: FadeEvent): FadeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FadeEvent.Define -> onDefine(event)
            is FadeEvent.Probe -> onProbe(event.nowMs)
            FadeEvent.Reset -> onReset()
        }
    }

    private fun onDefine(e: FadeEvent.Define): FadeState {
        // Failed 一旦落定不被后续常规事件覆盖：保留原失败原因与失败态。
        if (stage == FadeStage.Failed) {
            return state
        }
        if (e.fadeInStartMs < 0L || e.fadeInEndMs < e.fadeInStartMs ||
            e.fadeOutStartMs < e.fadeInEndMs || e.fadeOutEndMs < e.fadeOutStartMs
        ) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FadeMark.INVALID
            lastHint = "invalid-envelope"
            stage = FadeStage.Failed
            reason = "envelope points out of order"
            return state
        }
        envelope = FadeEnvelope(
            fadeInStartMs = e.fadeInStartMs,
            fadeInEndMs = e.fadeInEndMs,
            fadeOutStartMs = e.fadeOutStartMs,
            fadeOutEndMs = e.fadeOutEndMs,
        )
        state = state.copy(configured = true, gain = 0)
        reason = null
        lastMark = FadeMark.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    private fun onProbe(nowMs: Long): FadeState {
        val env = envelope
        if (env == null) {
            lastMark = FadeMark.OFF
            lastHint = "no-envelope"
            return state
        }
        val gain: Int
        when {
            nowMs < env.fadeInStartMs || nowMs > env.fadeOutEndMs -> {
                gain = 0
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = FadeMark.CLAMPED
                lastHint = "out-of-range"
            }
            nowMs <= env.fadeInEndMs -> {
                gain = rampUp(env, nowMs)
                stats = stats.copy(rampCount = stats.rampCount + 1)
                lastMark = FadeMark.RAMP
                lastHint = null
            }
            nowMs < env.fadeOutStartMs -> {
                gain = 1000
                stats = stats.copy(holdCount = stats.holdCount + 1)
                lastMark = FadeMark.HOLD
                lastHint = null
            }
            else -> {
                gain = rampDown(env, nowMs)
                stats = stats.copy(rampCount = stats.rampCount + 1)
                lastMark = FadeMark.RAMP
                lastHint = null
            }
        }
        state = state.copy(gain = gain)
        refreshStage()
        return state
    }

    private fun rampUp(env: FadeEnvelope, nowMs: Long): Int {
        val denom = env.fadeInEndMs - env.fadeInStartMs
        if (denom <= 0L) return 1000
        val raw = (nowMs - env.fadeInStartMs) * 1000L / denom
        return raw.toInt().coerceIn(0, 1000)
    }

    private fun rampDown(env: FadeEnvelope, nowMs: Long): Int {
        val denom = env.fadeOutEndMs - env.fadeOutStartMs
        if (denom <= 0L) return 0
        val raw = 1000L - (nowMs - env.fadeOutStartMs) * 1000L / denom
        return raw.toInt().coerceIn(0, 1000)
    }

    private fun onReset(): FadeState {
        envelope = null
        state = FadeState(gain = 0, configured = false)
        stage = FadeStage.Empty
        reason = null
        lastMark = FadeMark.PLAIN
        lastHint = null
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == FadeStage.Failed) return
        stage = when {
            !state.configured -> FadeStage.Empty
            stats.clampedCount > 0 -> FadeStage.Degraded
            else -> FadeStage.Ready
        }
    }
}
