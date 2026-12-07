package io.legado.app.core.host.chapfade

/**
 * 章节淡入淡出过渡状态机迁移器（纯 JVM，可单测；不读系统钟、不取随机数）。
 * 进度 0–1000 与时长换算不透明度 0–1000 与剩余毫秒；缓动按整数分段，乘法走 Long 中间量防溢出。
 */
class ChapfadeHost {

    /** 当前帧快照（不可变，外部只读）。 */
    var frame: FadeFrame = FadeFrame(gain = 0, remainMs = 0L, configured = false)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: FadeStage = FadeStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FadeMark = FadeMark.PLAIN
        private set

    /** 最近一次可读提示码；无则为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ChapfadeStats = ChapfadeStats.Empty
        private set

    private var configured: Boolean = false
    private var durationMs: Long = 0L
    private var ease: FadeEase = FadeEase.LINEAR

    /** 事件入口。 */
    fun dispatch(event: FadeEvent): FadeFrame {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FadeEvent.Configure -> onConfigure(event)
            is FadeEvent.Probe -> onProbe(event.progress, event.nowMs)
            FadeEvent.Reset -> onReset()
        }
    }

    private fun onConfigure(e: FadeEvent.Configure): FadeFrame {
        if (e.durationMs <= 0L) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FadeMark.INVALID
            lastHint = "invalid-duration"
            stage = FadeStage.Failed
            reason = "durationMs must be positive"
            return frame
        }
        configured = true
        durationMs = e.durationMs
        ease = e.ease
        reason = ""
        lastHint = ""
        lastMark = FadeMark.PLAIN
        stage = FadeStage.Ready
        frame = FadeFrame(gain = 0, remainMs = durationMs, configured = true)
        return frame
    }

    private fun onProbe(progress: Int, nowMs: Long): FadeFrame {
        if (!configured) {
            lastMark = FadeMark.OFF
            lastHint = "no-config"
            return frame
        }
        var p = progress
        when {
            p < 0 -> {
                p = 0
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = FadeMark.CLAMPED
                lastHint = "progress-below-zero"
            }
            p > 1000 -> {
                p = 1000
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = FadeMark.CLAMPED
                lastHint = "progress-above-1000"
            }
            else -> lastMark = FadeMark.PLAIN
        }
        val remainRaw = durationMs - durationMs * p.toLong() / 1000L
        val remainMs = if (remainRaw < 0L) 0L else remainRaw
        val eased = easeGain(p)
        val gain = eased.first
        val mark = eased.second
        stats = when (mark) {
            FadeMark.LINEAR -> stats.copy(linearCount = stats.linearCount + 1)
            else -> stats.copy(easedCount = stats.easedCount + 1)
        }
        if (p == 0 || p == 1000) {
            stats = stats.copy(edgeCount = stats.edgeCount + 1)
        }
        frame = FadeFrame(gain = gain, remainMs = remainMs, configured = true)
        lastMark = if (lastMark == FadeMark.CLAMPED) FadeMark.CLAMPED else mark
        refreshStage()
        return frame
    }

    /** 整数分段缓动：返回不透明度与对应处置标记。nowMs 仅作入参保留，不参与取值。 */
    private fun easeGain(p: Int): Pair<Int, FadeMark> {
        val pl = p.toLong()
        return when (ease) {
            FadeEase.LINEAR -> p to FadeMark.LINEAR
            FadeEase.EASE_IN -> {
                val raw = pl * pl / 1000L
                raw.toInt().coerceIn(0, 1000) to FadeMark.IN
            }
            FadeEase.EASE_OUT -> {
                val q = 1000L - pl
                val raw = 1000L - q * q / 1000L
                raw.toInt().coerceIn(0, 1000) to FadeMark.OUT
            }
            FadeEase.EASE_IN_OUT -> {
                val raw = if (p <= 500) {
                    2L * pl * pl / 1000L
                } else {
                    val q = 1000L - pl
                    1000L - 2L * q * q / 1000L
                }
                raw.toInt().coerceIn(0, 1000) to FadeMark.INOUT
            }
        }
    }

    private fun onReset(): FadeFrame {
        configured = false
        durationMs = 0L
        ease = FadeEase.LINEAR
        frame = FadeFrame(gain = 0, remainMs = 0L, configured = false)
        stage = FadeStage.Empty
        reason = ""
        lastMark = FadeMark.PLAIN
        lastHint = ""
        return frame
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == FadeStage.Failed) return
        stage = when {
            !configured -> FadeStage.Empty
            stats.clampedCount > 0 -> FadeStage.Degraded
            else -> FadeStage.Ready
        }
    }
}
