package io.legado.app.core.host.thumbgrip

/**
 * 抓取拖动状态机（纯 JVM，可单测；不读系统钟、不取随机数）。
 * 按下点相对中心记偏移，拖动时按偏移反推新中心并夹紧在轨道内；残差不超过阈值即回弹吸附。
 */
class ThumbgripHost {

    /** 当前帧快照（不可变，外部只读）。 */
    var frame: GripFrame = GripFrame(0, 0, 0, false, false)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: GripStage = GripStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: GripMark = GripMark.PLAIN
        private set

    /** 最近一次可读提示码；无则为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ThumbgripStats = ThumbgripStats.Empty
        private set

    private var configured: Boolean = false
    private var thumbWidth: Int = 0
    private var trackLength: Int = 0
    private var snapThreshold: Int = 0
    private var center: Int = 0
    private var grabOffset: Int = 0
    private var gripped: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: GripEvent): GripFrame {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is GripEvent.Configure -> onConfigure(event)
            is GripEvent.Press -> onPress(event.pressX, event.nowMs)
            is GripEvent.Drag -> onDrag(event.pointerX, event.nowMs)
            is GripEvent.Release -> onRelease(event.nowMs)
            GripEvent.Reset -> onReset()
        }
    }

    private fun onConfigure(e: GripEvent.Configure): GripFrame {
        if (e.thumbWidth <= 0 || e.trackLength <= 0 || e.trackLength < e.thumbWidth || e.snapThreshold < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = GripMark.INVALID
            lastHint = "invalid-grip-config"
            stage = GripStage.Failed
            reason = "thumbWidth, trackLength and snapThreshold out of range"
            return frame
        }
        configured = true
        thumbWidth = e.thumbWidth
        trackLength = e.trackLength
        snapThreshold = e.snapThreshold
        center = trackLength / 2
        grabOffset = 0
        gripped = false
        reason = ""
        lastHint = ""
        lastMark = GripMark.PLAIN
        stage = GripStage.Ready
        frame = GripFrame(grabOffset = 0, oldCenter = center, center = center, snapped = false, gripped = false)
        return frame
    }

    private fun onPress(pressX: Int, nowMs: Long): GripFrame {
        if (!configured) {
            lastMark = GripMark.OFF
            lastHint = "no-config"
            return frame
        }
        val half = thumbWidth / 2
        val offset = pressX - center
        if (offset < -half || offset > half) {
            gripped = false
            grabOffset = 0
            stats = stats.copy(outsideCount = stats.outsideCount + 1)
            lastMark = GripMark.OUTSIDE
            lastHint = "press-outside-thumb"
            refreshStage()
            frame = GripFrame(grabOffset = 0, oldCenter = center, center = center, snapped = false, gripped = false)
            return frame
        }
        gripped = true
        grabOffset = offset
        lastMark = GripMark.PLAIN
        lastHint = ""
        frame = GripFrame(grabOffset = grabOffset, oldCenter = center, center = center, snapped = false, gripped = true)
        return frame
    }

    private fun onDrag(pointerX: Int, nowMs: Long): GripFrame {
        if (!configured) {
            lastMark = GripMark.OFF
            lastHint = "no-config"
            return frame
        }
        if (!gripped) {
            lastMark = GripMark.OFF
            lastHint = "not-gripped"
            return frame
        }
        stats = stats.copy(dragCount = stats.dragCount + 1)
        val oldCenter = center
        val minCenter = thumbWidth / 2
        val maxCenter = trackLength - thumbWidth / 2
        val rawCenter = pointerX - grabOffset
        val newCenter = rawCenter.coerceIn(minCenter, maxCenter)
        val residual = if (newCenter >= oldCenter) newCenter - oldCenter else oldCenter - newCenter
        val snapped = residual <= snapThreshold
        if (snapped) {
            center = oldCenter
            stats = stats.copy(snapCount = stats.snapCount + 1)
            lastMark = GripMark.SNAP
            lastHint = "snap-back"
        } else {
            center = newCenter
            lastMark = GripMark.PLAIN
            lastHint = ""
        }
        frame = GripFrame(
            grabOffset = grabOffset,
            oldCenter = oldCenter,
            center = center,
            snapped = snapped,
            gripped = true,
        )
        return frame
    }

    private fun onRelease(nowMs: Long): GripFrame {
        gripped = false
        grabOffset = 0
        lastMark = GripMark.PLAIN
        lastHint = ""
        frame = GripFrame(grabOffset = 0, oldCenter = center, center = center, snapped = false, gripped = false)
        return frame
    }

    private fun onReset(): GripFrame {
        configured = false
        thumbWidth = 0
        trackLength = 0
        snapThreshold = 0
        center = 0
        grabOffset = 0
        gripped = false
        frame = GripFrame(0, 0, 0, false, false)
        stage = GripStage.Empty
        reason = ""
        lastMark = GripMark.PLAIN
        lastHint = ""
        return frame
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == GripStage.Failed) return
        stage = when {
            !configured -> GripStage.Empty
            stats.outsideCount > 0 -> GripStage.Degraded
            else -> GripStage.Ready
        }
    }
}
