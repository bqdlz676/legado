package io.legado.app.core.host.waveform

/**
 * 波形整形状态机（纯 JVM，可单测；不读系统钟）。
 * 给线性进度做缓入缓出：三次曲线 3t²−2t³，五次曲线 6t⁵−15t⁴+10t³；
 * 两端点必须精确取 0 与 1；进度越界夹紧到 [0,1]。
 */
class WaveformHost {

    /** 当前快照（不可变，外部只读）。 */
    var state: WaveState = WaveState(raw = 0.0, eased = 0.0, configured = false)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: WaveStage = WaveStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WaveMark = WaveMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WaveformStats = WaveformStats.Empty
        private set

    private var mode: WaveMode? = null

    /**
     * 事件入口。
     * 为什么事件分派收口在本方法：四态迁移与累计计数只随本入口推进，外部不就地改 state/stage，
     * 保证同一序列重放的状态与统计可复算，Failed 落定后不被常规事件覆盖。
     */
    fun dispatch(event: WaveEvent): WaveState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WaveEvent.Select -> onSelect(event.mode)
            is WaveEvent.Transform -> onTransform(event.raw)
            WaveEvent.Reset -> onReset()
        }
    }

    private fun onSelect(mode: WaveMode): WaveState {
        this.mode = mode
        state = state.copy(configured = true)
        reason = null
        lastMark = WaveMark.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    private fun onTransform(raw: Double): WaveState {
        val curve = mode
        if (curve == null) {
            lastMark = WaveMark.OFF
            lastHint = "no-mode"
            return state
        }
        if (!raw.isFinite()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = WaveMark.INVALID
            lastHint = "non-finite-raw"
            stage = WaveStage.Failed
            reason = "raw progress is not finite"
            return state
        }
        val clamped = raw.coerceIn(0.0, 1.0)
        if (clamped != raw) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = WaveMark.CLAMPED
            lastHint = "raw-out-of-range"
        }
        val eased = when (curve) {
            WaveMode.CUBIC -> cubic(clamped)
            WaveMode.QUINTIC -> quintic(clamped)
        }
        state = WaveState(raw = clamped, eased = eased, configured = true)
        stats = stats.copy(transformCount = stats.transformCount + 1)
        if (clamped == 0.0 || clamped == 1.0) {
            stats = stats.copy(endpointCount = stats.endpointCount + 1)
            if (lastMark != WaveMark.CLAMPED) lastMark = WaveMark.ENDPOINT
        } else if (lastMark != WaveMark.CLAMPED) {
            lastMark = WaveMark.MID
        }
        refreshStage()
        return state
    }

    private fun onReset(): WaveState {
        mode = null
        state = WaveState(raw = 0.0, eased = 0.0, configured = false)
        stage = WaveStage.Empty
        reason = null
        lastMark = WaveMark.PLAIN
        lastHint = null
        return state
    }

    private fun cubic(t: Double): Double {
        return 3.0 * t * t - 2.0 * t * t * t
    }

    private fun quintic(t: Double): Double {
        val t2 = t * t
        val t3 = t2 * t
        val t4 = t3 * t
        val t5 = t4 * t
        return 6.0 * t5 - 15.0 * t4 + 10.0 * t3
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == WaveStage.Failed) return
        stage = when {
            !state.configured -> WaveStage.Empty
            stats.clampedCount > 0 -> WaveStage.Degraded
            else -> WaveStage.Ready
        }
    }
}
