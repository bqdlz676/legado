package io.legado.app.core.host.syncclock

/**
 * 逻辑时钟对齐状态机（纯 JVM，可单测）。
 * ① 修正时刻 = 设备时刻 − 偏移；② 区间 = 修正时刻 ± 偏移绝对值；③ 偏移不超阈值 Ready；
 * ④ 超阈值 Degraded 仍给区间；⑤ 基准/设备时刻/容忍上限非正走非法；⑥ 四态收口。
 */
class SyncclockHost {

    var state: ClockState = ClockState(false, 0L, 0L, 0L, 0L, 0L)
        private set

    var stage: ClockStage = ClockStage.Empty
        private set

    var reason: String = ""
        private set

    var lastMark: ClockMark = ClockMark.PLAIN
        private set

    var lastHint: String = ""
        private set

    var stats: ClockStats = ClockStats.Empty
        private set

    private var configured: Boolean = false
    private var drifted: Boolean = false

    fun dispatch(event: ClockEvent): ClockState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ClockEvent.Align -> onAlign(event.deviceNowMs, event.offsetMs, event.toleranceMs, event.nowMs)
            is ClockEvent.Fail -> onFail(event.reason)
            ClockEvent.Reset -> onReset()
        }
    }

    private fun onAlign(deviceNowMs: Long, offsetMs: Long, toleranceMs: Long, nowMs: Long): ClockState {
        if (nowMs < 0 || deviceNowMs < 0 || toleranceMs < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = ClockMark.INVALID
            lastHint = "non-positive-input"
            stage = ClockStage.Failed
            reason = "clock-input-not-positive"
            return state
        }
        val corrected = deviceNowMs - offsetMs
        val band = if (offsetMs < 0) -offsetMs else offsetMs
        val lower = corrected - band
        val upper = corrected + band
        this.drifted = band > toleranceMs
        configured = true
        state = ClockState(!drifted, corrected, lower, upper, offsetMs, band)
        if (drifted) {
            stats = stats.copy(driftedCount = stats.driftedCount + 1)
            lastMark = ClockMark.DRIFTED
        } else {
            stats = stats.copy(alignedCount = stats.alignedCount + 1)
            lastMark = ClockMark.ALIGNED
        }
        lastHint = ""
        refreshStage()
        return state
    }

    private fun onFail(reason: String): ClockState {
        stage = ClockStage.Failed
        this.reason = reason
        lastMark = ClockMark.FAILED
        lastHint = "clock-failed"
        return state
    }

    private fun onReset(): ClockState {
        state = ClockState(false, 0L, 0L, 0L, 0L, 0L)
        configured = false
        drifted = false
        reason = ""
        lastMark = ClockMark.PLAIN
        lastHint = ""
        stage = ClockStage.Empty
        return state
    }

    private fun refreshStage() {
        if (stage == ClockStage.Failed) return
        stage = when {
            !configured -> ClockStage.Empty
            drifted -> ClockStage.Degraded
            else -> ClockStage.Ready
        }
    }
}
