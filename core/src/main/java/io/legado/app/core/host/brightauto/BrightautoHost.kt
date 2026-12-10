package io.legado.app.core.host.brightauto

/**
 * 昼夜色温调度状态机迁移器（纯 JVM 整数，可单测，不碰系统时钟）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 夜间判定：`now >= sunset || now < sunrise`；白天取反。
 * - ② 过渡窗口宽 [WINDOW_MIN]：日落前后窗口由昼入夜，日出前后窗口由夜入昼，进度 0–100。
 * - ③ 建议色温 0–1000：夜间 1000、白天 0，窗口内按进度整数插值。
 * - ④ 时刻越界（不在 [0,1439]）或日出不早于日落进 Failed；当前分钟越界钳制计 Degraded。
 * - ⑤ 过渡期标记优先于夜间与钳制标记。
 * - ⑥ 四态 Ready / Degraded（钳制）/ Empty（日程或当前时刻未齐）/ Failed（reason 空串表正常）。
 *
 * Host 不取系统时钟；`nowMs: Long` 由壳层下发，仅随快照留存。
 */
class BrightautoHost {

    private companion object {
        const val MIN_MINUTE = 0
        const val MAX_MINUTE = 1439
        const val WINDOW_MIN = 60
        const val WARMTH_MAX = 1000
        const val PROGRESS_MAX = 100
    }

    /** 当前调度输出快照（不可变，外部只读）。 */
    var state: AutoState = AutoState(
        sunrise = MIN_MINUTE,
        sunset = MAX_MINUTE,
        nowMinute = MIN_MINUTE,
        night = false,
        warmth = 0,
        progress = 0,
        nowMs = 0L,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BrightautoStage = BrightautoStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，无 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BrightautoMark = BrightautoMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BrightautoStats = BrightautoStats.Empty
        private set

    private var sunrise: Int = MIN_MINUTE
    private var sunset: Int = MAX_MINUTE
    private var nowMinute: Int = MIN_MINUTE
    private var nowMs: Long = 0L
    private var scheduleSet: Boolean = false
    private var nowSet: Boolean = false
    private var degraded: Boolean = false
    private var lastClamped: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: BrightautoEvent): AutoState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BrightautoEvent.SetSchedule -> onSetSchedule(event.sunrise, event.sunset)
            is BrightautoEvent.SetNow -> onSetNow(event.nowMinute, event.nowMs)
            is BrightautoEvent.Reset -> onReset()
        }
    }

    private fun onSetSchedule(rawSunrise: Int, rawSunset: Int): AutoState {
        if (stage is BrightautoStage.Failed) {
            reject()
            return state
        }
        if (rawSunrise !in MIN_MINUTE..MAX_MINUTE ||
            rawSunset !in MIN_MINUTE..MAX_MINUTE ||
            rawSunrise >= rawSunset
        ) {
            fail("日程时刻非法：sunrise=$rawSunrise sunset=$rawSunset")
            return state
        }
        sunrise = rawSunrise
        sunset = rawSunset
        scheduleSet = true
        if (nowSet) {
            recompute()
        } else {
            stage = BrightautoStage.Empty
        }
        return state
    }

    private fun onSetNow(rawMinute: Int, ms: Long): AutoState {
        if (stage is BrightautoStage.Failed) {
            reject()
            return state
        }
        val minute = rawMinute.coerceIn(MIN_MINUTE, MAX_MINUTE)
        lastClamped = minute != rawMinute
        if (lastClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        nowMinute = minute
        nowMs = ms
        nowSet = true
        if (scheduleSet) {
            recompute()
        } else {
            stage = BrightautoStage.Empty
        }
        return state
    }

    private fun onReset(): AutoState {
        sunrise = MIN_MINUTE
        sunset = MAX_MINUTE
        nowMinute = MIN_MINUTE
        nowMs = 0L
        scheduleSet = false
        nowSet = false
        degraded = false
        lastClamped = false
        reason = ""
        lastMark = BrightautoMark.PLAIN
        state = AutoState(
            sunrise = MIN_MINUTE,
            sunset = MAX_MINUTE,
            nowMinute = MIN_MINUTE,
            night = false,
            warmth = 0,
            progress = 0,
            nowMs = 0L,
        )
        stage = BrightautoStage.Empty
        return state
    }

    /** 按日程与当前分钟重算夜间、色温与过渡进度。 */
    private fun recompute() {
        val night = nowMinute >= sunset || nowMinute < sunrise
        var warmth = if (night) WARMTH_MAX else 0
        var progress = 0
        var transition = false

        val eveStart = sunset - WINDOW_MIN
        // 入夜过渡窗止于日落边界（不含）：到点即入夜，满色温、进度归零。
        if (nowMinute in eveStart until sunset) {
            transition = true
            progress = (nowMinute - eveStart) * PROGRESS_MAX / (2 * WINDOW_MIN)
            warmth = progress * WARMTH_MAX / PROGRESS_MAX
        } else {
            val mornStart = sunrise - WINDOW_MIN
            val mornEnd = sunrise + WINDOW_MIN
            if (nowMinute in mornStart until mornEnd) {
                transition = true
                progress = (nowMinute - mornStart) * PROGRESS_MAX / (2 * WINDOW_MIN)
                warmth = WARMTH_MAX - progress * WARMTH_MAX / PROGRESS_MAX
            }
        }

        progress = progress.coerceIn(0, PROGRESS_MAX)
        warmth = warmth.coerceIn(0, WARMTH_MAX)
        if (transition) {
            stats = stats.copy(transitionCount = stats.transitionCount + 1)
        } else if (night) {
            stats = stats.copy(nightCount = stats.nightCount + 1)
        }
        state = AutoState(
            sunrise = sunrise,
            sunset = sunset,
            nowMinute = nowMinute,
            night = night,
            warmth = warmth,
            progress = progress,
            nowMs = nowMs,
        )
        lastMark = when {
            transition -> BrightautoMark.TRANSITION
            night -> BrightautoMark.NIGHT
            lastClamped -> BrightautoMark.CLAMPED
            else -> BrightautoMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
    }

    private fun refreshStage() {
        stage = when {
            stage is BrightautoStage.Failed -> BrightautoStage.Failed
            !scheduleSet || !nowSet -> BrightautoStage.Empty
            degraded -> BrightautoStage.Degraded
            else -> BrightautoStage.Ready
        }
    }

    private fun reject() {
        lastMark = BrightautoMark.REJECTED
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + 1,
            invalidCount = stats.invalidCount + 1,
        )
    }

    private fun fail(reason: String) {
        this.reason = reason
        stage = BrightautoStage.Failed
        lastMark = BrightautoMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}
