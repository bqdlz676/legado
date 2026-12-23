package io.legado.app.core.host.timefmt

/**
 * 时长文本格式化宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 格式化口径：
 * - 负秒数进 Failed；0 与 1–59 秒记 BELOW_MIN，文本「不足 1 分」；
 * - 60–3599 秒记 MINUTES，文本「y 分 z 秒」，小时被截断；
 * - 3600 秒及以上记 HOURS，文本「x 小时 y 分」，秒被截断；
 * - 达到 [UPPER_BOUND_SECONDS] 落 CAPPED：小时截到 [MAX_HOURS]，分钟秒归零，
 *   落 Degraded；上界截断只影响展示，原始秒数仍原样保留在结论中。
 */
class TimefmtHost {

    /** 当前格式化只读快照（不可变，外部只读）。 */
    var state: FmtState = FmtState(
        FmtOutcome(0, 0, 0, 0, "", FmtBand.BELOW_MIN),
        0L,
        "",
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: TimefmtStage = TimefmtStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FmtMark = FmtMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TimefmtStats = TimefmtStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: FmtEvent): FmtState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FmtEvent.Format -> onFormat(event.rule, event.nowMs)
            FmtEvent.Reset -> onReset()
        }
    }

    private fun onFormat(rule: FmtRule, nowMs: Long): FmtState {
        if (rule.totalSeconds < 0) {
            stage = TimefmtStage.Failed
            reason = "秒数为负：totalSeconds=${rule.totalSeconds}"
            lastMark = FmtMark.INVALID
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            state = FmtState(state.outcome, nowMs, reason)
            return state
        }
        val outcome = formatOne(rule.totalSeconds)
        val capped = outcome.band == FmtBand.CAPPED
        stage = if (capped) TimefmtStage.Degraded else TimefmtStage.Ready
        reason = if (capped) "时长超出展示上界，已截断为上限" else ""
        lastMark = if (capped) FmtMark.CAPPED else FmtMark.PLAIN
        stats = stats.copy(
            formattedCount = stats.formattedCount + 1,
            cappedCount = stats.cappedCount + if (capped) 1 else 0,
        )
        state = FmtState(outcome, nowMs, reason)
        return state
    }

    /** 按秒数分段拆分单位并产出文本；超限走截断档。 */
    private fun formatOne(totalSeconds: Int): FmtOutcome = when {
        totalSeconds >= UPPER_BOUND_SECONDS -> FmtOutcome(
            totalSeconds = totalSeconds,
            hours = MAX_HOURS,
            minutes = 0,
            seconds = 0,
            label = "$MAX_HOURS 小时以上",
            band = FmtBand.CAPPED,
        )
        totalSeconds < SECONDS_PER_MINUTE -> FmtOutcome(
            totalSeconds = totalSeconds,
            hours = 0,
            minutes = 0,
            seconds = totalSeconds,
            label = "不足 1 分",
            band = FmtBand.BELOW_MIN,
        )
        totalSeconds < SECONDS_PER_HOUR -> {
            val minutes = totalSeconds / SECONDS_PER_MINUTE
            val seconds = totalSeconds % SECONDS_PER_MINUTE
            FmtOutcome(
                totalSeconds = totalSeconds,
                hours = 0,
                minutes = minutes,
                seconds = seconds,
                label = "$minutes 分 $seconds 秒",
                band = FmtBand.MINUTES,
            )
        }
        else -> {
            val hours = totalSeconds / SECONDS_PER_HOUR
            val minutes = (totalSeconds % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
            FmtOutcome(
                totalSeconds = totalSeconds,
                hours = hours,
                minutes = minutes,
                seconds = 0,
                label = "$hours 小时 $minutes 分",
                band = FmtBand.HOURS,
            )
        }
    }

    private fun onReset(): FmtState {
        stage = TimefmtStage.Empty
        reason = ""
        lastMark = FmtMark.PLAIN
        state = FmtState(
            FmtOutcome(0, 0, 0, 0, "", FmtBand.BELOW_MIN),
            0L,
            "",
        )
        return state
    }
}
