package io.legado.app.core.host.wavetrace

import kotlin.math.sqrt

/**
 * 翻页轨迹采样状态机（纯 JVM，可单测；不读系统钟）。
 * 起止点之间走一条弓弧：纵向位置用三次缓入缓出（两端速度为 0），法向挠度按 4t(1−t) 分布，
 * 起止端挠度恒为 0；比例越界夹紧到 [0,1]。
 */
class WavetraceHost {

    /** 当前快照（不可变，外部只读）。 */
    var state: TraceState = TraceState(x = 0.0, y = 0.0, curvature = 0.0, configured = false)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: TraceStage = TraceStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: TraceMark = TraceMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WavetraceStats = WavetraceStats.Empty
        private set

    private var trace: Trace? = null

    private data class Trace(
        val startX: Double,
        val startY: Double,
        val endX: Double,
        val endY: Double,
        val bend: Double,
    )

    /**
     * 事件入口。
     * 为什么事件分派收口在本方法：轨迹装载与取样只随本入口推进，外部不就地改起止点，
     * 保证同一序列重放的采样位置与挠度可复算，Failed 落定后不被常规事件覆盖。
     */
    fun dispatch(event: TraceEvent): TraceState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TraceEvent.Define -> onDefine(event)
            is TraceEvent.Sample -> onSample(event.ratio)
            TraceEvent.Reset -> onReset()
        }
    }

    private fun onDefine(e: TraceEvent.Define): TraceState {
        if (!e.startX.isFinite() || !e.startY.isFinite() || !e.endX.isFinite() ||
            !e.endY.isFinite() || !e.bend.isFinite()
        ) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = TraceMark.INVALID
            lastHint = "non-finite-point"
            stage = TraceStage.Failed
            reason = "trace point or bend is not finite"
            return state
        }
        trace = Trace(
            startX = e.startX,
            startY = e.startY,
            endX = e.endX,
            endY = e.endY,
            bend = e.bend,
        )
        state = state.copy(configured = true)
        reason = null
        lastMark = TraceMark.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    private fun onSample(rawRatio: Double): TraceState {
        val tr = trace
        if (tr == null) {
            lastMark = TraceMark.OFF
            lastHint = "no-trace"
            return state
        }
        if (!rawRatio.isFinite()) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = TraceMark.INVALID
            lastHint = "non-finite-ratio"
            stage = TraceStage.Failed
            reason = "sample ratio is not finite"
            return state
        }
        val clamped = rawRatio.coerceIn(0.0, 1.0)
        if (clamped != rawRatio) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = TraceMark.CLAMPED
            lastHint = "ratio-out-of-range"
        }
        val eased = easeInOutCubic(clamped)
        val dx = tr.endX - tr.startX
        val dy = tr.endY - tr.startY
        val len = sqrt(dx * dx + dy * dy)
        val nx: Double
        val ny: Double
        if (len > 0.0) {
            nx = -dy / len
            ny = dx / len
        } else {
            nx = 0.0
            ny = 1.0
        }
        val bow = tr.bend * 4.0 * clamped * (1.0 - clamped)
        val lx = tr.startX + dx * eased
        val ly = tr.startY + dy * eased
        val x = lx + nx * bow
        val y = ly + ny * bow
        state = TraceState(x = x, y = y, curvature = bow, configured = true)
        stats = stats.copy(sampleCount = stats.sampleCount + 1)
        if (clamped == 0.0 || clamped == 1.0) {
            stats = stats.copy(endpointCount = stats.endpointCount + 1)
            if (lastMark != TraceMark.CLAMPED) lastMark = TraceMark.ENDPOINT
        } else if (lastMark != TraceMark.CLAMPED) {
            lastMark = TraceMark.MID
        }
        refreshStage()
        return state
    }

    private fun onReset(): TraceState {
        trace = null
        state = TraceState(x = 0.0, y = 0.0, curvature = 0.0, configured = false)
        stage = TraceStage.Empty
        reason = null
        lastMark = TraceMark.PLAIN
        lastHint = null
        return state
    }

    /** 三次缓入缓出：t=0 与 t=1 处导数（速度）为 0。 */
    private fun easeInOutCubic(t: Double): Double {
        return 3.0 * t * t - 2.0 * t * t * t
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == TraceStage.Failed) return
        stage = when {
            !state.configured -> TraceStage.Empty
            stats.clampedCount > 0 -> TraceStage.Degraded
            else -> TraceStage.Ready
        }
    }
}
