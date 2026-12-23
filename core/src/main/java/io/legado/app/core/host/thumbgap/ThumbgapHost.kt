package io.legado.app.core.host.thumbgap

/**
 * 行程与页码映射状态机（纯 JVM，可单测；不读系统钟、不取随机数）。
 * 两端留白扣掉滑块宽后得有效行程；页码与落点横坐标双向映射，全部整数运算，中间量走 Long 防溢出。
 */
class ThumbgapHost {

    /** 当前帧快照（不可变，外部只读）。 */
    var frame: GapFrame = GapFrame(0, 0, 0, 0, false)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: GapStage = GapStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: GapMark = GapMark.PLAIN
        private set

    /** 最近一次可读提示码；无则为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ThumbgapStats = ThumbgapStats.Empty
        private set

    private var configured: Boolean = false
    private var trackLength: Int = 0
    private var leftPad: Int = 0
    private var rightPad: Int = 0
    private var thumbWidth: Int = 0
    private var totalPages: Int = 0
    private var effectiveTravel: Int = 0

    /** 事件入口。 */
    fun dispatch(event: GapEvent): GapFrame {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is GapEvent.Configure -> onConfigure(event)
            is GapEvent.Map -> onMap(event.page, event.nowMs)
            is GapEvent.Land -> onLand(event.pointerX, event.nowMs)
            GapEvent.Reset -> onReset()
        }
    }

    private fun onConfigure(e: GapEvent.Configure): GapFrame {
        if (e.trackLength <= 0 || e.leftPad < 0 || e.rightPad < 0 || e.thumbWidth <= 0 || e.totalPages <= 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = GapMark.INVALID
            lastHint = "invalid-gap-config"
            stage = GapStage.Failed
            reason = "track, pads, thumbWidth and totalPages out of range"
            return frame
        }
        configured = true
        trackLength = e.trackLength
        leftPad = e.leftPad
        rightPad = e.rightPad
        thumbWidth = e.thumbWidth
        totalPages = e.totalPages
        effectiveTravel = (trackLength - leftPad - rightPad - thumbWidth).coerceAtLeast(0)
        reason = ""
        lastHint = ""
        lastMark = GapMark.PLAIN
        stage = GapStage.Ready
        frame = GapFrame(effectiveTravel = effectiveTravel, permille = 0, landingPage = 1, mappedPage = 1, configured = true)
        return frame
    }

    private fun onMap(rawPage: Int, nowMs: Long): GapFrame {
        if (!configured) {
            lastMark = GapMark.OFF
            lastHint = "no-config"
            return frame
        }
        stats = stats.copy(mapCount = stats.mapCount + 1)
        var page = rawPage
        if (page < 1) {
            page = 1
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = GapMark.CLAMPED
            lastHint = "page-below-one"
        } else if (page > totalPages) {
            page = totalPages
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = GapMark.CLAMPED
            lastHint = "page-above-total"
        } else {
            lastMark = GapMark.PLAIN
        }
        val permille = when {
            totalPages == 1 -> 0
            else -> ((page - 1).toLong() * PER_MILLE / (totalPages - 1).toLong()).toInt().coerceIn(0, PER_MILLE)
        }
        if (permille == 0 || permille == PER_MILLE) {
            stats = stats.copy(edgeCount = stats.edgeCount + 1)
            if (lastMark == GapMark.PLAIN) {
                lastMark = GapMark.EDGE
            }
        }
        frame = frame.copy(effectiveTravel = effectiveTravel, permille = permille, mappedPage = page, landingPage = frame.landingPage)
        refreshStage()
        return frame
    }

    private fun onLand(pointerX: Int, nowMs: Long): GapFrame {
        if (!configured) {
            lastMark = GapMark.OFF
            lastHint = "no-config"
            return frame
        }
        stats = stats.copy(landCount = stats.landCount + 1)
        val start = leftPad + thumbWidth / 2
        val end = trackLength - rightPad - thumbWidth / 2
        if (effectiveTravel <= 0) {
            frame = frame.copy(effectiveTravel = 0, permille = 0, landingPage = 1, mappedPage = frame.mappedPage)
            lastMark = GapMark.PLAIN
            return frame
        }
        var rawPermille = (pointerX - start).toLong() * PER_MILLE / effectiveTravel.toLong()
        if (rawPermille < 0) {
            rawPermille = 0
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = GapMark.CLAMPED
            lastHint = "pointer-before-start"
        } else if (rawPermille > PER_MILLE) {
            rawPermille = PER_MILLE.toLong()
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = GapMark.CLAMPED
            lastHint = "pointer-after-end"
        } else {
            lastMark = GapMark.PLAIN
        }
        val permille = rawPermille.toInt()
        val landingPage = when {
            totalPages == 1 -> 1
            else -> {
                val p = 1 + permille.toLong() * (totalPages - 1) / PER_MILLE
                p.toInt().coerceIn(1, totalPages)
            }
        }
        if (permille == 0 || permille == PER_MILLE) {
            stats = stats.copy(edgeCount = stats.edgeCount + 1)
            if (lastMark == GapMark.PLAIN) {
                lastMark = GapMark.EDGE
            }
        }
        frame = frame.copy(effectiveTravel = effectiveTravel, permille = permille, landingPage = landingPage, mappedPage = frame.mappedPage)
        refreshStage()
        return frame
    }

    private fun onReset(): GapFrame {
        configured = false
        trackLength = 0
        leftPad = 0
        rightPad = 0
        thumbWidth = 0
        totalPages = 0
        effectiveTravel = 0
        frame = GapFrame(0, 0, 0, 0, false)
        stage = GapStage.Empty
        reason = ""
        lastMark = GapMark.PLAIN
        lastHint = ""
        return frame
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == GapStage.Failed) return
        stage = when {
            !configured -> GapStage.Empty
            stats.clampedCount > 0 -> GapStage.Degraded
            else -> GapStage.Ready
        }
    }

    private companion object {
        const val PER_MILLE: Int = 1000
    }
}
