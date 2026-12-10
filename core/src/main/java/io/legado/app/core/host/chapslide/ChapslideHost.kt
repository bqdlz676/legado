package io.legado.app.core.host.chapslide

/**
 * 章节平移过渡状态机迁移器（纯 JVM，可单测；不读系统钟、不取随机数）。
 * 进度 0–1000 配画布宽，推算新旧两页各自平移距离；偏移夹紧在 [-width, width]，不出画布。
 */
class ChapslideHost {

    /** 当前帧快照（不可变，外部只读）。 */
    var frame: SlideFrame = SlideFrame(oldOffset = 0, newOffset = 0, progress = 0, configured = false)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: SlideStage = SlideStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SlideMark = SlideMark.PLAIN
        private set

    /** 最近一次可读提示码；无则为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ChapslideStats = ChapslideStats.Empty
        private set

    private var configured: Boolean = false
    private var canvasWidth: Int = 0

    /** 事件入口。 */
    fun dispatch(event: SlideEvent): SlideFrame {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SlideEvent.Configure -> onConfigure(event)
            is SlideEvent.Probe -> onProbe(event.progress, event.direction, event.nowMs)
            SlideEvent.Reset -> onReset()
        }
    }

    private fun onConfigure(e: SlideEvent.Configure): SlideFrame {
        if (e.canvasWidth <= 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = SlideMark.INVALID
            lastHint = "invalid-canvas"
            stage = SlideStage.Failed
            reason = "canvasWidth must be positive"
            return frame
        }
        configured = true
        canvasWidth = e.canvasWidth
        reason = ""
        lastHint = ""
        lastMark = SlideMark.PLAIN
        stage = SlideStage.Ready
        frame = SlideFrame(oldOffset = 0, newOffset = -canvasWidth, progress = 0, configured = true)
        return frame
    }

    private fun onProbe(progress: Int, direction: SlideDirection, nowMs: Long): SlideFrame {
        if (!configured) {
            lastMark = SlideMark.OFF
            lastHint = "no-config"
            return frame
        }
        var p = progress
        when {
            p < 0 -> {
                p = 0
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = SlideMark.CLAMPED
                lastHint = "progress-below-zero"
            }
            p > PROGRESS_MAX -> {
                p = PROGRESS_MAX
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = SlideMark.CLAMPED
                lastHint = "progress-above-1000"
            }
            else -> lastMark = SlideMark.PLAIN
        }
        val moved = (canvasWidth.toLong() * p / PROGRESS_MAX).toInt()
        val rawOld: Int
        val rawNew: Int
        when (direction) {
            SlideDirection.FORWARD -> {
                rawOld = -moved
                rawNew = -(canvasWidth - moved)
                stats = stats.copy(forwardCount = stats.forwardCount + 1)
            }
            SlideDirection.BACKWARD -> {
                rawOld = canvasWidth - moved
                rawNew = moved - canvasWidth
                stats = stats.copy(backwardCount = stats.backwardCount + 1)
            }
        }
        val oldOffset = rawOld.coerceIn(-canvasWidth, canvasWidth)
        val newOffset = rawNew.coerceIn(-canvasWidth, canvasWidth)
        if (p == 0 || p == PROGRESS_MAX) {
            stats = stats.copy(edgeCount = stats.edgeCount + 1)
        }
        frame = SlideFrame(oldOffset = oldOffset, newOffset = newOffset, progress = p, configured = true)
        lastMark = when {
            lastMark == SlideMark.CLAMPED -> SlideMark.CLAMPED
            direction == SlideDirection.FORWARD -> SlideMark.FORWARD
            else -> SlideMark.BACKWARD
        }
        refreshStage()
        return frame
    }

    private fun onReset(): SlideFrame {
        configured = false
        canvasWidth = 0
        frame = SlideFrame(oldOffset = 0, newOffset = 0, progress = 0, configured = false)
        stage = SlideStage.Empty
        reason = ""
        lastMark = SlideMark.PLAIN
        lastHint = ""
        return frame
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == SlideStage.Failed) return
        stage = when {
            !configured -> SlideStage.Empty
            stats.clampedCount > 0 -> SlideStage.Degraded
            else -> SlideStage.Ready
        }
    }
}
