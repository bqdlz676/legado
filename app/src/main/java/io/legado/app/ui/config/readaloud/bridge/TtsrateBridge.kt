package io.legado.app.ui.config.readaloud.bridge

import io.legado.app.core.host.ttsrate.RateEvent
import io.legado.app.core.host.ttsrate.RateMark
import io.legado.app.core.host.ttsrate.RateStage
import io.legado.app.core.host.ttsrate.RateState
import io.legado.app.core.host.ttsrate.TtsrateHost
import io.legado.app.core.host.ttsrate.TtsrateStats

/**
 * 语速档位桥（纯 JVM，无 Android / Compose 依赖）。
 *
 * 职责边界：
 *  - 只把面板的载入上下文 / 档位换算 / 复位动作翻译成 core `ttsrate` 事件；
 *    档位线性映射倍率、越界夹紧到上下界、倍率保留一位小数等口径全部收口在 [TtsrateHost]，
 *    本桥不复制换算公式。
 */
class TtsrateBridge(
    private val host: TtsrateHost = TtsrateHost(),
) {

    /** 载入换算上下文；上下界相等或倒置由 core 落 Failed。 */
    fun loadContext(minDial: Int, maxDial: Int, minRate: Double, maxRate: Double) {
        host.dispatch(RateEvent.LoadContext(minDial, maxDial, minRate, maxRate))
    }

    /** 换算一次档位；[nowMs] 由面板传入，core 不读系统钟。 */
    fun convert(dial: Int, nowMs: Long) {
        host.dispatch(RateEvent.Convert(dial, nowMs))
    }

    /** 复位到初始快照（累计统计不清零）。 */
    fun reset() {
        host.dispatch(RateEvent.Reset)
    }

    /** 当前换算快照只读视图。 */
    fun snapshot(): TtsrateView {
        val state = host.state
        return TtsrateView(
            rate = state.rate,
            dial = state.dial,
            clamped = state.clamped,
            loaded = state.loaded,
            lastEventMs = state.lastEventMs,
            stage = host.stage,
            reason = host.reason,
            lastMark = host.lastMark,
            lastHint = host.lastHint,
            stats = host.stats,
        )
    }
}

/**
 * 一帧语速换算对照视图（app 上屏模型，纯数据）。
 *
 * @property rate 引擎倍率（保留一位小数）。
 * @property dial 夹紧后的有效档位。
 * @property clamped 本次换算是否越界夹紧。
 * @property loaded 是否已载入换算上下文。
 * @property lastEventMs 最近一次事件时间戳（壳层传入）。
 * @property stage core 显式四态：Ready / Degraded / Empty / Failed。
 * @property reason Failed 携带原因；常规态为 null。
 * @property lastMark 最近一次处置标记。
 * @property lastHint 最近一次可读提示码；无则 null。
 * @property stats 累计只读统计。
 */
data class TtsrateView(
    val rate: Double,
    val dial: Int,
    val clamped: Boolean,
    val loaded: Boolean,
    val lastEventMs: Long,
    val stage: RateStage,
    val reason: String?,
    val lastMark: RateMark,
    val lastHint: String?,
    val stats: TtsrateStats,
)

/**
 * 倍率人读文案纯函数：保留一位小数并附倍率号；未载上下文（倍率 0）返回空串落空态文案。
 * 纯 JVM，供面板倍率行与单测复用同一口径。
 */
fun rateDisplay(rate: Double): String {
    if (!rate.isFinite() || rate <= 0.0) return ""
    return String.format("%.1f×", rate)
}

/**
 * 档位文案纯函数：未载上下文返回空串；否则给出夹紧后档位。
 * 纯 JVM，供面板档位行与单测复用同一口径。
 */
fun dialLabel(state: RateState): String {
    if (!state.loaded) return ""
    return "档位 ${state.dial}"
}
