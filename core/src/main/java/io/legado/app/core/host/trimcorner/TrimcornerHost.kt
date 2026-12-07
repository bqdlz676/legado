package io.legado.app.core.host.trimcorner

/**
 * 圆角宿主（纯 JVM 整数几何，无 IO、无系统时钟、无协程、无正则、无随机）。
 *
 * 判定口径（按顺序命中即返回）：
 * - 任一尺寸为负：进 Failed 态，记非法输入。
 * - 页宽或页高为 0：进 Empty 态，记零页。
 * - 半径超过半短边：进 Degraded 态，按半短边夹取半径，记越界。
 * - 夹取后半径为 0：进 Degraded 态，退化为直角，弧段数为 0。
 * - 以上均未命中：进 Ready 态，按半径折算四角弧段总数。
 */
class TrimcornerHost {

    private val recorder = TrimcornerStatsRecorder()

    private var initialized = false
    private var current: TrimCornerStage = TrimCornerStage.Empty
    private var last: TrimCornerOut = blankState(0L)

    /** 投递一个圆角探测事件，返回圆弧结果。 */
    fun accept(event: TrimCornerEvent): TrimCornerOut = when (event) {
        is TrimCornerEvent.Probe -> probe(
            pageWidth = event.pageWidth,
            pageHeight = event.pageHeight,
            radius = event.radius,
            nowMs = event.nowMs,
        )

        TrimCornerEvent.Reset -> onReset()
    }

    /** 上报页宽、页高与圆角半径，返回增量、弧段数与退化标志。 */
    fun probe(
        pageWidth: Int,
        pageHeight: Int,
        radius: Int,
        nowMs: Long,
    ): TrimCornerOut {
        recorder.recordEvent()
        if (pageWidth < 0 || pageHeight < 0 || radius < 0) {
            recorder.recordFailed()
            recorder.recordNegativeInput()
            current = TrimCornerStage.Failed
            initialized = true
            last = TrimCornerOut(0, 0, 0, false, REASON_NEGATIVE, nowMs)
            return last
        }
        if (pageWidth == 0 || pageHeight == 0) {
            recorder.recordEmpty()
            recorder.recordZeroPage()
            current = TrimCornerStage.Empty
            initialized = true
            last = TrimCornerOut(0, 0, 0, false, REASON_ZERO, nowMs)
            return last
        }
        val shortSide = minOf(pageWidth, pageHeight)
        val maxRadius = shortSide / 2
        val overflow = radius > maxRadius
        val clamped = if (overflow) maxRadius else radius
        val arc = buildArc(clamped)
        if (overflow) {
            recorder.recordDegraded()
            recorder.recordOverflow()
            current = TrimCornerStage.Degraded
            initialized = true
            last = TrimCornerOut(
                radius = arc.radius,
                increment = arc.increment,
                arcSegments = arc.segments,
                degenerates = arc.radius == 0,
                reason = REASON_OVERFLOW,
                nowMs = nowMs,
            )
            return last
        }
        if (arc.radius == 0) {
            recorder.recordDegraded()
            recorder.recordRightAngle()
            current = TrimCornerStage.Degraded
            initialized = true
            last = TrimCornerOut(
                radius = 0,
                increment = 0,
                arcSegments = 0,
                degenerates = true,
                reason = REASON_RIGHT_ANGLE,
                nowMs = nowMs,
            )
            return last
        }
        recorder.recordReady()
        current = TrimCornerStage.Ready
        initialized = true
        last = TrimCornerOut(
            radius = arc.radius,
            increment = arc.increment,
            arcSegments = arc.segments,
            degenerates = false,
            reason = REASON_OK,
            nowMs = nowMs,
        )
        return last
    }

    /** 当前圆弧只读结果。 */
    fun state(): TrimCornerOut = last

    /** 当前宿主显式状态。 */
    fun stage(): TrimCornerStage = if (!initialized) TrimCornerStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): TrimcornerStats = recorder.snapshot()

    private fun onReset(): TrimCornerOut {
        initialized = false
        current = TrimCornerStage.Empty
        last = blankState(0L)
        return last
    }

    private fun buildArc(radius: Int): CornerArc {
        if (radius == 0) {
            return CornerArc(0, 0, 0)
        }
        val perCorner = radius / SEGMENT_DIVISOR
        val segments = if (perCorner == 0) MIN_SEGMENTS else perCorner
        return CornerArc(radius, radius, segments * CORNER_COUNT)
    }

    private fun blankState(nowMs: Long): TrimCornerOut =
        TrimCornerOut(0, 0, 0, false, REASON_OK, nowMs)

    private companion object {
        const val SEGMENT_DIVISOR = 8
        const val MIN_SEGMENTS = 1
        const val CORNER_COUNT = 4

        const val REASON_OK = "ok"
        const val REASON_RIGHT_ANGLE = "rightAngle"
        const val REASON_OVERFLOW = "overflow"
        const val REASON_ZERO = "zeroPage"
        const val REASON_NEGATIVE = "negative"
    }
}
