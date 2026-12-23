package io.legado.app.core.host.statspan

/**
 * 时段聚合状态机（纯 JVM，可单测；不读系统钟）。
 * 同日多条分钟数累加；负分钟剔除；窗口 = [nowDay - windowDays + 1, nowDay]；
 * 日均 = 总分钟 / 活跃天（整除），无活跃日为 0；峰值日取分钟最大者，并列取最早天序号，无源为 -1。
 */
class StatspanHost {

    private var days: List<SpanDay> = emptyList()
    private var window: SpanWindow = SpanWindow(0, 0, 0, 0, -1)
    private var stage: SpanStage = SpanStage.Empty
    private val recorder = StatspanStatsRecorder()

    /** 投递事件，返回聚合回执。 */
    fun accept(event: SpanEvent): SpanResult {
        recorder.recordEvent()
        return when (event) {
            is SpanEvent.DataReady -> onDataReady(event.days)
            is SpanEvent.Compile -> onCompile(event.nowDay, event.windowDays)
            is SpanEvent.Reset -> onReset()
        }
    }

    /** 当前窗口只读快照。 */
    fun window(): SpanWindow = window

    /** 当前宿主四态。 */
    fun stage(): SpanStage = stage

    /** 当前累计统计只读快照。 */
    fun stats(): StatspanStats = recorder.snapshot()

    private fun onDataReady(days: List<SpanDay>): SpanResult {
        this.days = days
        stage = if (days.isEmpty()) SpanStage.Empty else SpanStage.Ready
        return SpanResult(window, SpanMark.Ok, "")
    }

    private fun onCompile(nowDay: Int, windowDays: Int): SpanResult {
        if (days.isEmpty()) {
            stage = SpanStage.Empty
            return SpanResult(window, SpanMark.EmptySource, "无源逐日记录")
        }
        if (windowDays <= 0) {
            stage = SpanStage.Failed
            recorder.recordInvalid()
            return SpanResult(window, SpanMark.InvalidWindow, "窗口长度非正整数")
        }
        val valid = days.filter { it.minutes >= 0 }
        val skipped = days.size - valid.size
        if (valid.isEmpty()) {
            window = SpanWindow(windowDays, 0, 0, 0, -1)
            stage = SpanStage.Failed
            recorder.recordInvalid()
            return SpanResult(window, SpanMark.Invalid, "记录全为非法负分钟")
        }
        window = aggregate(valid, nowDay, windowDays)
        recorder.settleWindow(window)
        recorder.recordSource(valid.size)
        return when {
            window.activeDays == 0 -> {
                stage = SpanStage.Degraded
                SpanResult(window, SpanMark.Degraded, "窗口内无活跃记录")
            }
            skipped > 0 -> {
                stage = SpanStage.Degraded
                SpanResult(window, SpanMark.Degraded, "含被跳过的非法记录")
            }
            else -> {
                stage = SpanStage.Ready
                SpanResult(window, SpanMark.Ok, "")
            }
        }
    }

    private fun onReset(): SpanResult {
        days = emptyList()
        window = SpanWindow(0, 0, 0, 0, -1)
        stage = SpanStage.Empty
        return SpanResult(window, SpanMark.Ok, "")
    }

    /** 纯函数聚合：入参合法单日记录，出参窗口快照；不持有时钟、不依赖外部状态。 */
    fun aggregate(records: List<SpanDay>, nowDay: Int, windowDays: Int): SpanWindow {
        val start = nowDay - windowDays + 1
        val byDay = LinkedHashMap<Int, Int>()
        for (record in records) {
            if (record.dayIndex in start..nowDay) {
                byDay[record.dayIndex] = (byDay[record.dayIndex] ?: 0) + record.minutes
            }
        }
        var total = 0
        var active = 0
        var peakDay = -1
        var peakMinutes = -1
        for (entry in byDay.toSortedMap().entries) {
            total += entry.value
            if (entry.value > 0) {
                active += 1
                if (entry.value > peakMinutes) {
                    peakMinutes = entry.value
                    peakDay = entry.key
                }
            }
        }
        val avg = if (active == 0) 0 else total / active
        return SpanWindow(windowDays, total, active, avg, peakDay)
    }
}
