package io.legado.app.core.host.trimedge

/**
 * 裁边宿主（纯 JVM 整数几何，无 IO、无系统时钟、无协程、无正则、无随机）。
 *
 * 判定口径（按顺序命中即返回）：
 * - 任一尺寸为负：进 Failed 态，记非法输入。
 * - 页宽或页高为 0：进 Empty 态，记零页。
 * - 两倍裁边宽吃满页宽或页高：进 Degraded 态，记裁边吃满，矩形按零宽兜底。
 * - 版心宽小于 200：进 Degraded 态，记过窄。
 * - 以上均未命中：进 Ready 态，给出版心矩形与四边留白。
 */
class TrimedgeHost {

    private val recorder = TrimedgeStatsRecorder()

    private var initialized = false
    private var current: TrimEdgeStage = TrimEdgeStage.Empty
    private var last: TrimEdgeOut = blankState(0L)

    /** 投递一个裁边探测事件，返回版心结果。 */
    fun accept(event: TrimEdgeEvent): TrimEdgeOut = when (event) {
        is TrimEdgeEvent.Probe -> probe(
            pageWidth = event.pageWidth,
            pageHeight = event.pageHeight,
            trim = event.trim,
            nowMs = event.nowMs,
        )

        TrimEdgeEvent.Reset -> onReset()
    }

    /** 上报页宽、页高与裁边宽，返回版心矩形与留白。 */
    fun probe(
        pageWidth: Int,
        pageHeight: Int,
        trim: Int,
        nowMs: Long,
    ): TrimEdgeOut {
        recorder.recordEvent()
        if (pageWidth < 0 || pageHeight < 0 || trim < 0) {
            recorder.recordFailed()
            recorder.recordNegativeInput()
            current = TrimEdgeStage.Failed
            initialized = true
            last = TrimEdgeOut(
                rect = TrimEdgeRect(0, 0, 0, 0),
                marginLeft = 0,
                marginTop = 0,
                marginRight = 0,
                marginBottom = 0,
                contentWidth = 0,
                contentHeight = 0,
                tooNarrow = false,
                reason = REASON_NEGATIVE,
                nowMs = nowMs,
            )
            return last
        }
        if (pageWidth == 0 || pageHeight == 0) {
            recorder.recordEmpty()
            recorder.recordZeroPage()
            current = TrimEdgeStage.Empty
            initialized = true
            last = TrimEdgeOut(
                rect = TrimEdgeRect(0, 0, 0, 0),
                marginLeft = 0,
                marginTop = 0,
                marginRight = 0,
                marginBottom = 0,
                contentWidth = 0,
                contentHeight = 0,
                tooNarrow = false,
                reason = REASON_ZERO,
                nowMs = nowMs,
            )
            return last
        }
        val contentWidth = pageWidth - 2 * trim
        val contentHeight = pageHeight - 2 * trim
        if (contentWidth <= 0 || contentHeight <= 0) {
            recorder.recordDegraded()
            recorder.recordOverflow()
            current = TrimEdgeStage.Degraded
            initialized = true
            last = TrimEdgeOut(
                rect = TrimEdgeRect(0, 0, 0, 0),
                marginLeft = trim,
                marginTop = trim,
                marginRight = pageWidth - trim,
                marginBottom = pageHeight - trim,
                contentWidth = contentWidth,
                contentHeight = contentHeight,
                tooNarrow = true,
                reason = REASON_OVERFLOW,
                nowMs = nowMs,
            )
            return last
        }
        val rect = TrimEdgeRect(
            left = trim,
            top = trim,
            right = pageWidth - trim,
            bottom = pageHeight - trim,
        )
        if (contentWidth < TOO_NARROW_LIMIT) {
            recorder.recordDegraded()
            recorder.recordNarrow()
            current = TrimEdgeStage.Degraded
            initialized = true
            last = TrimEdgeOut(
                rect = rect,
                marginLeft = trim,
                marginTop = trim,
                marginRight = pageWidth - rect.right,
                marginBottom = pageHeight - rect.bottom,
                contentWidth = contentWidth,
                contentHeight = contentHeight,
                tooNarrow = true,
                reason = REASON_NARROW,
                nowMs = nowMs,
            )
            return last
        }
        recorder.recordReady()
        current = TrimEdgeStage.Ready
        initialized = true
        last = TrimEdgeOut(
            rect = rect,
            marginLeft = trim,
            marginTop = trim,
            marginRight = pageWidth - rect.right,
            marginBottom = pageHeight - rect.bottom,
            contentWidth = contentWidth,
            contentHeight = contentHeight,
            tooNarrow = false,
            reason = REASON_OK,
            nowMs = nowMs,
        )
        return last
    }

    /** 当前版心只读结果。 */
    fun state(): TrimEdgeOut = last

    /** 当前宿主显式状态。 */
    fun stage(): TrimEdgeStage = if (!initialized) TrimEdgeStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): TrimedgeStats = recorder.snapshot()

    private fun onReset(): TrimEdgeOut {
        initialized = false
        current = TrimEdgeStage.Empty
        last = blankState(0L)
        return last
    }

    private fun blankState(nowMs: Long): TrimEdgeOut = TrimEdgeOut(
        rect = TrimEdgeRect(0, 0, 0, 0),
        marginLeft = 0,
        marginTop = 0,
        marginRight = 0,
        marginBottom = 0,
        contentWidth = 0,
        contentHeight = 0,
        tooNarrow = false,
        reason = REASON_OK,
        nowMs = nowMs,
    )

    private companion object {
        const val TOO_NARROW_LIMIT = 200

        const val REASON_OK = "ok"
        const val REASON_NARROW = "narrow"
        const val REASON_OVERFLOW = "overflow"
        const val REASON_ZERO = "zeroPage"
        const val REASON_NEGATIVE = "negative"
    }
}
