package io.legado.app.core.host.dotfield

/**
 * 点阵版心判定宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 判定口径（按优先级自上而下，先命中先返回）：
 * - 版心宽高或点距为负：参数非法，进 Failed 态。
 * - 点距为 0 或版心宽高为 0：无版心可排，进 Empty 态。
 * - 任一方向点数为 0：版心不足一点，进 Degraded 态。
 * - 其余为正常就绪态，文案键与建议均为空串。
 */
class DotfieldHost {

    private val recorder = DotfieldStatsRecorder()

    private var initialized = false
    private var last: FieldState = FieldState(0, 0, 0, 0, 0, 0L, 0, 0, false, FieldKind.None, "", "", "")
    private var lastMark: FieldMark = FieldMark.OK

    /**
     * 投递一个判定事件，返回版心只读快照。
     * 事件先归入判定或复位两条支路，判定前先累计 gauges 并登记时间戳，统计与点阵口径解耦，复位只清轨迹不清累计。
     */
    fun accept(event: FieldEvent): FieldState = when (event) {
        is FieldEvent.Gauge -> gauge(event.pageWidth, event.pageHeight, event.pitch, event.nowMs)
        is FieldEvent.Reset -> onReset()
    }

    /** 检查一组版心，返回横纵点数、总点数与余量。 */
    fun gauge(pageWidth: Int, pageHeight: Int, pitch: Int, nowMs: Long): FieldState {
        recorder.recordGauge(nowMs)
        if (pageWidth < MIN_VALUE || pageHeight < MIN_VALUE || pitch < MIN_VALUE) {
            return fail(pageWidth, pageHeight, pitch, "field parameter invalid")
        }
        if (pitch == ZERO || pageWidth == ZERO || pageHeight == ZERO) {
            recorder.recordEmpty()
            initialized = true
            lastMark = FieldMark.EMPTY
            val key = if (pitch == ZERO) KEY_EMPTY_PITCH else KEY_EMPTY_SIZE
            last = FieldState(
                pageWidth = pageWidth,
                pageHeight = pageHeight,
                pitch = pitch,
                cols = ZERO,
                rows = ZERO,
                totalDots = 0L,
                leftoverX = ZERO,
                leftoverY = ZERO,
                narrow = false,
                kind = FieldKind.Empty,
                copyKey = key,
                suggestion = SUGGEST_EMPTY,
                reason = "pitch or page size zero",
            )
            return last
        }
        val cols = pageWidth / pitch
        val rows = pageHeight / pitch
        val totalDots = cols.toLong() * rows.toLong()
        val leftoverX = pageWidth - cols * pitch
        val leftoverY = pageHeight - rows * pitch
        val narrow = cols == ZERO || rows == ZERO
        if (narrow) {
            recorder.recordNarrow()
            initialized = true
            lastMark = FieldMark.NARROW
            last = FieldState(
                pageWidth = pageWidth,
                pageHeight = pageHeight,
                pitch = pitch,
                cols = cols,
                rows = rows,
                totalDots = totalDots,
                leftoverX = leftoverX,
                leftoverY = leftoverY,
                narrow = true,
                kind = FieldKind.Narrow,
                copyKey = KEY_NARROW,
                suggestion = SUGGEST_NARROW,
                reason = "page smaller than one pitch",
            )
            return last
        }
        initialized = true
        lastMark = FieldMark.OK
        last = FieldState(
            pageWidth = pageWidth,
            pageHeight = pageHeight,
            pitch = pitch,
            cols = cols,
            rows = rows,
            totalDots = totalDots,
            leftoverX = leftoverX,
            leftoverY = leftoverY,
            narrow = false,
            kind = FieldKind.None,
            copyKey = "",
            suggestion = "",
            reason = "",
        )
        return last
    }

    /** 当前版心只读快照。 */
    fun state(): FieldState = last

    /** 当前宿主显式状态。 */
    fun stage(): FieldStage = when {
        !initialized -> FieldStage.Empty
        lastMark == FieldMark.EMPTY -> FieldStage.Empty
        lastMark == FieldMark.INVALID -> FieldStage.Failed
        lastMark == FieldMark.NARROW -> FieldStage.Degraded
        else -> FieldStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): DotfieldStats = recorder.snapshot()

    private fun fail(pageWidth: Int, pageHeight: Int, pitch: Int, reason: String): FieldState {
        recorder.recordInvalid()
        initialized = true
        lastMark = FieldMark.INVALID
        last = FieldState(
            pageWidth = pageWidth,
            pageHeight = pageHeight,
            pitch = pitch,
            cols = ZERO,
            rows = ZERO,
            totalDots = 0L,
            leftoverX = ZERO,
            leftoverY = ZERO,
            narrow = false,
            kind = FieldKind.Invalid,
            copyKey = "",
            suggestion = "",
            reason = reason,
        )
        return last
    }

    private fun onReset(): FieldState {
        initialized = false
        lastMark = FieldMark.OK
        last = FieldState(0, 0, 0, 0, 0, 0L, 0, 0, false, FieldKind.None, "", "", "")
        return last
    }

    private companion object {
        const val MIN_VALUE: Int = 0
        const val ZERO: Int = 0
        const val KEY_EMPTY_PITCH: String = "dotfield.empty.pitch"
        const val KEY_EMPTY_SIZE: String = "dotfield.empty.size"
        const val KEY_NARROW: String = "dotfield.narrow"
        const val SUGGEST_EMPTY: String = "补全版心宽高与点距后再排布"
        const val SUGGEST_NARROW: String = "版心不足一个点距，放大版心或缩小点距"
    }
}
