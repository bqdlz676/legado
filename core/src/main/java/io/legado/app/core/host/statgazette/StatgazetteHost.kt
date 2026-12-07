package io.legado.app.core.host.statgazette

/**
 * 统计卷册状态机（纯 JVM，可单测；不读系统钟）。
 * 同日多条页数累加；负页数剔除；活跃日 = 页数 >0 的不同天序号；
 * 最长连续天 = 活跃天序号递增后连续整数段最大长度；日均页 = 总页 / 活跃日，无活跃日为 0f。
 */
class StatgazetteHost {

    private var records: List<GazetteRecord> = emptyList()
    private var summary: GazetteSummary = GazetteSummary(0, 0, 0, 0f)
    private var stage: GazetteStage = GazetteStage.Empty
    private val recorder = StatgazetteStatsRecorder()

    /** 投递事件，返回汇总回执。 */
    fun accept(event: GazetteEvent): GazetteResult {
        recorder.recordEvent()
        return when (event) {
            is GazetteEvent.DataReady -> onDataReady(event.records)
            is GazetteEvent.Compile -> onCompile()
            is GazetteEvent.Reset -> onReset()
        }
    }

    /** 当前汇总只读快照。 */
    fun summary(): GazetteSummary = summary

    /** 当前宿主四态。 */
    fun stage(): GazetteStage = stage

    /** 当前累计统计只读快照。 */
    fun stats(): StatgazetteStats = recorder.snapshot()

    private fun onDataReady(records: List<GazetteRecord>): GazetteResult {
        this.records = records
        stage = if (records.isEmpty()) GazetteStage.Empty else GazetteStage.Ready
        return GazetteResult(summary, GazetteMark.Ok, null)
    }

    private fun onCompile(): GazetteResult {
        if (records.isEmpty()) {
            stage = GazetteStage.Empty
            return GazetteResult(summary, GazetteMark.EmptySource, "无源阅读记录")
        }
        val valid = records.filter { it.pages >= 0 }
        val skipped = records.size - valid.size
        summary = compile(valid)
        recorder.settleSummary(summary)
        recorder.recordRecords(valid.size)
        return when {
            valid.isEmpty() -> {
                stage = GazetteStage.Failed
                recorder.recordInvalid()
                GazetteResult(summary, GazetteMark.Invalid, "记录全为非法负页数")
            }
            skipped > 0 -> {
                stage = GazetteStage.Degraded
                GazetteResult(summary, GazetteMark.Degraded, "含被跳过的非法记录")
            }
            else -> {
                stage = GazetteStage.Ready
                GazetteResult(summary, GazetteMark.Ok, null)
            }
        }
    }

    private fun onReset(): GazetteResult {
        records = emptyList()
        summary = GazetteSummary(0, 0, 0, 0f)
        stage = GazetteStage.Empty
        return GazetteResult(summary, GazetteMark.Ok, null)
    }

    /** 纯函数汇总：入参单日记录，出参卷册快照；不持有时钟、不依赖外部状态。 */
    fun compile(records: List<GazetteRecord>): GazetteSummary {
        val byDay = LinkedHashMap<Int, Int>()
        for (record in records) {
            byDay[record.dayIndex] = (byDay[record.dayIndex] ?: 0) + record.pages
        }
        val active = byDay.filterValues { it > 0 }.keys.sorted()
        val total = records.sumOf { it.pages }
        val streak = longestStreak(active)
        val avg = if (active.isEmpty()) 0f else total.toFloat() / active.size
        return GazetteSummary(total, active.size, streak, avg)
    }

    /** 最长连续天数：递增天序号连续整数段最大长度；空表为 0。 */
    private fun longestStreak(days: List<Int>): Int {
        var best = 0
        var run = 0
        var previous: Int? = null
        for (day in days) {
            run = if (previous != null && day == previous + 1) run + 1 else 1
            if (run > best) {
                best = run
            }
            previous = day
        }
        return best
    }
}

/** 状态机回执：当前汇总 + 判定标记 + 可读原因。 */
data class GazetteResult(
    val summary: GazetteSummary,
    val mark: GazetteMark,
    val reason: String?,
)
