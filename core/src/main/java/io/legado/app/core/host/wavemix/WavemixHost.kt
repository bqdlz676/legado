package io.legado.app.core.host.wavemix

/**
 * 两段动效叠加状态机（纯 JVM，可单测；不读系统钟）。
 * 主段与副段按权重归一化混合位置与透明度；负权重夹紧为 0；
 * 权重和 ≤ 0 时回退主段（不做无权重的空混合）。
 */
class WavemixHost {

    /** 当前快照（不可变，外部只读）。 */
    var state: MixState = MixState(x = 0.0, y = 0.0, alpha = 0.0, usedFallback = false, configured = false)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: MixStage = MixStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: MixMark = MixMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WavemixStats = WavemixStats.Empty
        private set

    /**
     * 事件入口。
     * 为什么事件分派收口在本方法：权重归一与叠加结果只随本入口推进，外部不就地改两段权重，
     * 保证同一序列重放的混合位置与回退标记可复算，Failed 落定后不被常规事件覆盖。
     */
    fun dispatch(event: MixEvent): MixState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is MixEvent.Blend -> onBlend(event)
            MixEvent.Reset -> onReset()
        }
    }

    private fun onBlend(e: MixEvent.Blend): MixState {
        if (!e.mainX.isFinite() || !e.mainY.isFinite() || !e.mainAlpha.isFinite() ||
            !e.altX.isFinite() || !e.altY.isFinite() || !e.altAlpha.isFinite() ||
            !e.mainWeight.isFinite() || !e.altWeight.isFinite()
        ) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = MixMark.INVALID
            lastHint = "non-finite-blend"
            stage = MixStage.Failed
            reason = "blend input is not finite"
            return state
        }
        var mainW = e.mainWeight.coerceAtLeast(0.0)
        var altW = e.altWeight.coerceAtLeast(0.0)
        if (mainW != e.mainWeight || altW != e.altWeight) {
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
            lastHint = "negative-weight-clamped"
        }
        val sum = mainW + altW
        if (sum <= 0.0) {
            state = MixState(
                x = e.mainX,
                y = e.mainY,
                alpha = e.mainAlpha,
                usedFallback = true,
                configured = true,
            )
            stats = stats.copy(blendCount = stats.blendCount + 1, fallbackCount = stats.fallbackCount + 1)
            lastMark = MixMark.FALLBACK
            refreshStage()
            return state
        }
        mainW /= sum
        altW /= sum
        val x = mainW * e.mainX + altW * e.altX
        val y = mainW * e.mainY + altW * e.altY
        val alpha = mainW * e.mainAlpha + altW * e.altAlpha
        state = MixState(x = x, y = y, alpha = alpha, usedFallback = false, configured = true)
        stats = stats.copy(blendCount = stats.blendCount + 1)
        lastMark = MixMark.MIXED
        refreshStage()
        return state
    }

    private fun onReset(): MixState {
        state = MixState(x = 0.0, y = 0.0, alpha = 0.0, usedFallback = false, configured = false)
        stage = MixStage.Empty
        reason = null
        lastMark = MixMark.PLAIN
        lastHint = null
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == MixStage.Failed) return
        stage = when {
            !state.configured -> MixStage.Empty
            stats.degradedCount > 0 -> MixStage.Degraded
            else -> MixStage.Ready
        }
    }
}
