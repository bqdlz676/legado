package io.legado.app.core.host.chapcurl

/**
 * 章节卷曲过渡状态机迁移器（纯 JVM，可单测；不读系统钟、不取随机数）。
 * 进度 0–1000 配卷曲方向，推算卷曲宽度、阴影带宽与折角坐标；全部整数，乘法走 Long 中间量防溢出。
 */
class ChapcurlHost {

    /** 当前帧快照（不可变，外部只读）。 */
    var frame: CurlFrame = CurlFrame(curlWidth = 0, shadowBand = 0, cornerX = 0, cornerY = 0, configured = false)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: CurlStage = CurlStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: CurlMark = CurlMark.PLAIN
        private set

    /** 最近一次可读提示码；无则为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ChapcurlStats = ChapcurlStats.Empty
        private set

    private var configured: Boolean = false
    private var canvasWidth: Int = 0
    private var canvasHeight: Int = 0

    /** 事件入口。 */
    fun dispatch(event: CurlEvent): CurlFrame {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is CurlEvent.Configure -> onConfigure(event)
            is CurlEvent.Probe -> onProbe(event.progress, event.direction, event.nowMs)
            CurlEvent.Reset -> onReset()
        }
    }

    private fun onConfigure(e: CurlEvent.Configure): CurlFrame {
        if (e.canvasWidth <= 0 || e.canvasHeight <= 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = CurlMark.INVALID
            lastHint = "invalid-canvas"
            stage = CurlStage.Failed
            reason = "canvas dimensions must be positive"
            return frame
        }
        configured = true
        canvasWidth = e.canvasWidth
        canvasHeight = e.canvasHeight
        reason = ""
        lastHint = ""
        lastMark = CurlMark.PLAIN
        stage = CurlStage.Ready
        frame = CurlFrame(curlWidth = 0, shadowBand = 0, cornerX = canvasWidth, cornerY = 0, configured = true)
        return frame
    }

    private fun onProbe(progress: Int, direction: CurlDirection, nowMs: Long): CurlFrame {
        if (!configured) {
            lastMark = CurlMark.OFF
            lastHint = "no-config"
            return frame
        }
        var p = progress
        when {
            p < 0 -> {
                p = 0
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = CurlMark.CLAMPED
                lastHint = "progress-below-zero"
            }
            p > 1000 -> {
                p = 1000
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = CurlMark.CLAMPED
                lastHint = "progress-above-1000"
            }
            else -> lastMark = CurlMark.PLAIN
        }
        val curlWidth = (canvasWidth.toLong() * p / 1000L).toInt()
        val shadowBand = curlWidth / 8
        val cornerY = (canvasHeight.toLong() * p / 1000L).toInt()
        val rawCornerX = when (direction) {
            CurlDirection.RIGHT -> canvasWidth - curlWidth
            CurlDirection.LEFT -> curlWidth
        }
        val cornerX = rawCornerX.coerceIn(0, canvasWidth)
        val clampedY = cornerY.coerceIn(0, canvasHeight)
        when (direction) {
            CurlDirection.LEFT -> stats = stats.copy(leftCount = stats.leftCount + 1)
            CurlDirection.RIGHT -> stats = stats.copy(rightCount = stats.rightCount + 1)
        }
        if (p == 0 || p == 1000) {
            stats = stats.copy(edgeCount = stats.edgeCount + 1)
        }
        frame = CurlFrame(
            curlWidth = curlWidth,
            shadowBand = shadowBand,
            cornerX = cornerX,
            cornerY = clampedY,
            configured = true,
        )
        lastMark = when {
            lastMark == CurlMark.CLAMPED -> CurlMark.CLAMPED
            direction == CurlDirection.LEFT -> CurlMark.LEFT
            else -> CurlMark.RIGHT
        }
        refreshStage()
        return frame
    }

    private fun onReset(): CurlFrame {
        configured = false
        canvasWidth = 0
        canvasHeight = 0
        frame = CurlFrame(curlWidth = 0, shadowBand = 0, cornerX = 0, cornerY = 0, configured = false)
        stage = CurlStage.Empty
        reason = ""
        lastMark = CurlMark.PLAIN
        lastHint = ""
        return frame
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == CurlStage.Failed) return
        stage = when {
            !configured -> CurlStage.Empty
            stats.clampedCount > 0 -> CurlStage.Degraded
            else -> CurlStage.Ready
        }
    }
}
