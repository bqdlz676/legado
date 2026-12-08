package io.legado.app.core.host.clipslot

/**
 * 跨段选区拆分宿主（纯 JVM，无 IO、无系统时钟、无协程、无正则、无随机）。
 *
 * 拆分口径：
 * - 任一段长度为负：进 Failed 态；分段总长为 0 或夹紧后选区为空：进 Empty 态。
 * - 选区越界（负偏移、起终颠倒、越过总长）：先夹紧到 [0, total]，再进 Degraded 态。
 * - 逐段扫描，与夹紧后选区相交的段各出一条摘录，记录段内起止偏移与字数。
 * - 命中两段及以上记一次跨段；总字数为夹紧后选区长度。
 */
class ClipslotHost {

    private val recorder = ClipslotStatsRecorder()

    private var initialized = false
    private var current: SlotStage = SlotStage.Empty
    private var last: SlotOut = blankState(0L)

    /** 投递一个选区拆分事件，返回拆分结果。 */
    fun accept(event: SlotEvent): SlotOut = when (event) {
        is SlotEvent.Report -> split(event.start, event.end, event.lengths, event.nowMs)
        SlotEvent.Reset -> onReset()
    }

    /** 上报选区起止与各段长度，返回逐段摘录。 */
    fun split(start: Int, end: Int, lengths: List<Int>, nowMs: Long): SlotOut {
        recorder.recordEvent()
        for (len in lengths) {
            if (len < 0) {
                recorder.recordFailed()
                current = SlotStage.Failed
                initialized = true
                last = blankState(nowMs)
                return last
            }
        }
        var total = 0
        for (len in lengths) {
            total += len
        }
        if (total == 0) {
            recorder.recordEmpty()
            current = SlotStage.Empty
            initialized = true
            last = blankState(nowMs)
            return last
        }
        val rawOutOfBounds = start < 0 || end < 0 || start > end || start > total || end > total
        var lo = start
        var hi = end
        if (lo < 0) {
            lo = 0
        }
        if (hi < 0) {
            hi = 0
        }
        if (hi > total) {
            hi = total
        }
        if (lo > hi) {
            val swap = lo
            lo = hi
            hi = swap
        }
        if (lo == hi) {
            recorder.recordEmpty()
            current = SlotStage.Empty
            initialized = true
            last = blankState(nowMs)
            return last
        }
        val pieces = ArrayList<SlotPiece>()
        var cursor = 0
        for (i in lengths.indices) {
            val segStart = cursor
            val segEnd = cursor + lengths[i]
            val a = if (lo > segStart) lo else segStart
            val b = if (hi < segEnd) hi else segEnd
            if (b > a) {
                pieces.add(SlotPiece(i, a - segStart, b - segStart, b - a))
            }
            cursor = segEnd
        }
        if (rawOutOfBounds) {
            recorder.recordDegraded()
            recorder.recordClamped()
            current = SlotStage.Degraded
        } else {
            recorder.recordReady()
            current = SlotStage.Ready
        }
        if (pieces.size > 1) {
            recorder.recordMultiSegment()
        }
        initialized = true
        last = SlotOut(
            pieces = pieces,
            segmentCount = pieces.size,
            totalChars = hi - lo,
            clampedStart = lo,
            clampedEnd = hi,
            nowMs = nowMs,
        )
        return last
    }

    /** 当前拆分只读结果。 */
    fun state(): SlotOut = last

    /** 当前宿主显式状态。 */
    fun stage(): SlotStage = if (!initialized) SlotStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): ClipslotStats = recorder.snapshot()

    private fun onReset(): SlotOut {
        initialized = false
        current = SlotStage.Empty
        last = blankState(0L)
        return last
    }

    private fun blankState(nowMs: Long): SlotOut =
        SlotOut(emptyList(), 0, 0, 0, 0, nowMs)
}
