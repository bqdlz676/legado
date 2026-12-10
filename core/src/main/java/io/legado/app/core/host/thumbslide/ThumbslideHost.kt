package io.legado.app.core.host.thumbslide

/**
 * 滑块位置推算状态机（纯 JVM，可单测；不读系统钟、不取随机数）。
 * 总页数与轨道长度配好后，按页号推滑块中心坐标、滑块宽与贴边标记；全部整数运算，中间量走 Long 防溢出。
 */
class ThumbslideHost {

    /** 当前帧快照（不可变，外部只读）。 */
    var frame: SlideThumbFrame = SlideThumbFrame(0, 0, false, false, 0, 0, false)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: SlideThumbStage = SlideThumbStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SlideThumbMark = SlideThumbMark.PLAIN
        private set

    /** 最近一次可读提示码；无则为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ThumbslideStats = ThumbslideStats.Empty
        private set

    private var configured: Boolean = false
    private var totalPages: Int = 0
    private var trackLength: Int = 0

    /** 事件入口。 */
    fun dispatch(event: SlideThumbEvent): SlideThumbFrame {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SlideThumbEvent.Configure -> onConfigure(event)
            is SlideThumbEvent.Probe -> onProbe(event.page, event.nowMs)
            SlideThumbEvent.Reset -> onReset()
        }
    }

    private fun onConfigure(e: SlideThumbEvent.Configure): SlideThumbFrame {
        if (e.totalPages <= 0 || e.trackLength <= 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = SlideThumbMark.INVALID
            lastHint = "invalid-track"
            stage = SlideThumbStage.Failed
            reason = "totalPages and trackLength must be positive"
            return frame
        }
        configured = true
        totalPages = e.totalPages
        trackLength = e.trackLength
        reason = ""
        lastHint = ""
        lastMark = SlideThumbMark.PLAIN
        stage = SlideThumbStage.Ready
        frame = compute(rawPage = 1)
        return frame
    }

    private fun onProbe(rawPage: Int, nowMs: Long): SlideThumbFrame {
        if (!configured) {
            lastMark = SlideThumbMark.OFF
            lastHint = "no-config"
            return frame
        }
        stats = stats.copy(probeCount = stats.probeCount + 1)
        frame = compute(rawPage)
        return frame
    }

    /** 几何收口：页号夹紧 → 滑块宽按页数份额夹到下限 → 千分比 → 中心坐标与贴边。 */
    private fun compute(rawPage: Int): SlideThumbFrame {
        var page = rawPage
        if (page < 1) {
            page = 1
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = SlideThumbMark.CLAMPED
            lastHint = "page-below-one"
        } else if (page > totalPages) {
            page = totalPages
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = SlideThumbMark.CLAMPED
            lastHint = "page-above-total"
        } else {
            lastMark = SlideThumbMark.PLAIN
        }
        val share = trackLength / totalPages
        // 轨道短于拇指下限（MIN_THUMB）时下限不可达，拇指宽回落为整轨宽，避免 coerceIn 空区间抛异常
        val thumbWidth = if (trackLength <= MIN_THUMB) {
            trackLength
        } else {
            share.coerceIn(MIN_THUMB, trackLength)
        }
        val progress = when {
            totalPages == 1 -> 0
            else -> {
                val p = (page - 1).toLong() * PER_MILLE / (totalPages - 1).toLong()
                p.toInt().coerceIn(0, PER_MILLE)
            }
        }
        val travel = (trackLength - thumbWidth).coerceAtLeast(0)
        val centerX = thumbWidth / 2 + (travel.toLong() * progress / PER_MILLE).toInt()
        val pasteLeft = centerX - thumbWidth / 2 <= 0
        val pasteRight = centerX + thumbWidth / 2 >= trackLength
        if (progress == 0 || progress == PER_MILLE) {
            stats = stats.copy(edgeCount = stats.edgeCount + 1)
            if (lastMark == SlideThumbMark.PLAIN) {
                lastMark = SlideThumbMark.EDGE
            }
        }
        frame = SlideThumbFrame(
            centerX = centerX,
            thumbWidth = thumbWidth,
            pasteLeft = pasteLeft,
            pasteRight = pasteRight,
            page = page,
            progress = progress,
            configured = true,
        )
        refreshStage()
        return frame
    }

    private fun onReset(): SlideThumbFrame {
        configured = false
        totalPages = 0
        trackLength = 0
        frame = SlideThumbFrame(0, 0, false, false, 0, 0, false)
        stage = SlideThumbStage.Empty
        reason = ""
        lastMark = SlideThumbMark.PLAIN
        lastHint = ""
        return frame
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == SlideThumbStage.Failed) return
        stage = when {
            !configured -> SlideThumbStage.Empty
            stats.clampedCount > 0 -> SlideThumbStage.Degraded
            else -> SlideThumbStage.Ready
        }
    }

    private companion object {
        const val MIN_THUMB: Int = 24
        const val PER_MILLE: Int = 1000
    }
}
