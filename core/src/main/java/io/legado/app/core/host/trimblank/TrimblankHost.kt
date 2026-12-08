package io.legado.app.core.host.trimblank

import kotlin.math.min

/**
 * 裁边空态宿主（纯 JVM，无 IO、无系统时钟、无协程、无正则、无随机）。
 *
 * 判定口径（按顺序命中即返回）：
 * - 任一尺寸为负：进 Failed 态，给参数修复建议。
 * - 页宽或页高为 0：进 Empty 态，给换尺寸建议。
 * - 两倍裁边宽吃满短边：进 Degraded 态，给收窄裁边建议。
 * - 圆角半径超过半短边：进 Degraded 态，给收圆角建议。
 * - 以上均未命中：进 Ready 态，给正常文案。
 */
class TrimblankHost {

    private val recorder = TrimblankStatsRecorder()

    private var initialized = false
    private var current: TrimBlankStage = TrimBlankStage.Empty
    private var last: TrimBlankOut = blankState(0L)

    /** 投递一个空态探测事件，返回文案结果。 */
    fun accept(event: TrimBlankEvent): TrimBlankOut = when (event) {
        is TrimBlankEvent.Probe -> probe(
            pageWidth = event.pageWidth,
            pageHeight = event.pageHeight,
            trim = event.trim,
            radius = event.radius,
            nowMs = event.nowMs,
        )

        TrimBlankEvent.Reset -> onReset()
    }

    /** 上报页宽、页高、裁边宽与圆角半径，返回命中的空态文案。 */
    fun probe(
        pageWidth: Int,
        pageHeight: Int,
        trim: Int,
        radius: Int,
        nowMs: Long,
    ): TrimBlankOut {
        recorder.recordEvent()
        if (pageWidth < 0 || pageHeight < 0 || trim < 0 || radius < 0) {
            recorder.recordFailed()
            recorder.recordIllegal()
            current = TrimBlankStage.Failed
            initialized = true
            last = TrimBlankOut(KEY_ILLEGAL, MSG_ILLEGAL, SUG_ILLEGAL, REASON_ILLEGAL, nowMs)
            return last
        }
        if (pageWidth == 0 || pageHeight == 0) {
            recorder.recordEmpty()
            recorder.recordZeroPage()
            current = TrimBlankStage.Empty
            initialized = true
            last = TrimBlankOut(KEY_ZERO, MSG_ZERO, SUG_ZERO, REASON_ZERO, nowMs)
            return last
        }
        val shortSide = min(pageWidth, pageHeight)
        if (trim * 2 >= shortSide) {
            recorder.recordDegraded()
            recorder.recordTrimOversize()
            current = TrimBlankStage.Degraded
            initialized = true
            last = TrimBlankOut(KEY_TRIM, MSG_TRIM, SUG_TRIM, REASON_TRIM, nowMs)
            return last
        }
        val maxRadius = shortSide / 2
        if (radius > maxRadius) {
            recorder.recordDegraded()
            recorder.recordCornerOverflow()
            current = TrimBlankStage.Degraded
            initialized = true
            last = TrimBlankOut(KEY_CORNER, MSG_CORNER, SUG_CORNER, REASON_CORNER, nowMs)
            return last
        }
        recorder.recordReady()
        current = TrimBlankStage.Ready
        initialized = true
        last = TrimBlankOut(KEY_READY, MSG_READY, SUG_READY, REASON_OK, nowMs)
        return last
    }

    /** 当前文案只读结果。 */
    fun state(): TrimBlankOut = last

    /** 当前宿主显式状态。 */
    fun stage(): TrimBlankStage = if (!initialized) TrimBlankStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): TrimblankStats = recorder.snapshot()

    private fun onReset(): TrimBlankOut {
        initialized = false
        current = TrimBlankStage.Empty
        last = blankState(0L)
        return last
    }

    private fun blankState(nowMs: Long): TrimBlankOut =
        TrimBlankOut("", "", "", REASON_OK, nowMs)

    private companion object {
        const val KEY_ZERO = "trim.blank.zero_page"
        const val KEY_TRIM = "trim.blank.trim_oversize"
        const val KEY_CORNER = "trim.blank.corner_overflow"
        const val KEY_ILLEGAL = "trim.blank.illegal"
        const val KEY_READY = "trim.ready"

        const val MSG_ZERO = "页面尺寸为 0，无法裁边。"
        const val MSG_TRIM = "裁边过宽，已经吃满版心。"
        const val MSG_CORNER = "圆角半径超出页面边界。"
        const val MSG_ILLEGAL = "尺寸参数无效，请检查裁边设置。"
        const val MSG_READY = "裁边参数正常。"

        const val SUG_ZERO = "检查源页宽高，或更换排版尺寸。"
        const val SUG_TRIM = "减小裁边宽度，或加大页面尺寸。"
        const val SUG_CORNER = "把圆角半径收到半短边以内。"
        const val SUG_ILLEGAL = "返回排版设置，把宽、高、裁边与圆角调到非负。"
        const val SUG_READY = "保持当前裁边与圆角设置。"

        const val REASON_OK = "ok"
        const val REASON_ZERO = "zeroPage"
        const val REASON_TRIM = "trimOversize"
        const val REASON_CORNER = "cornerOverflow"
        const val REASON_ILLEGAL = "illegal"
    }
}
