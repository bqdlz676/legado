package io.legado.app.core.host.locktimeout

/**
 * 锁定时效状态机（纯 JVM，可单测）。
 *
 * 判定要点（对应派单判据）：
 * - ① 给定上次活动时刻与当前时刻，算是否需重锁与剩余宽限秒数。
 * - ② 前台宽限 300 秒；切后台改用 30 秒后台宽限（前后台分别计）。
 * - ③ 轮询不刷新活动时刻，只按 nowMs 复算余量。
 * - ④ 余量低于 30 秒记 PENDING 降级观察；超出宽限置锁定。
 * - ⑤ 当前时刻早于上次活动时刻进 Failed（时钟回拨）。
 * - ⑥ 四态 Ready / Degraded(临近或已锁) / Empty(无活动) / Failed(回拨)。
 *
 * Host 不取系统时钟，所有时间均由 nowMs 入参带入。
 */
class LocktimeoutHost {

    private companion object {
        /** 前台宽限秒数（判据②）。 */
        const val GRACE_SEC = 300L

        /** 后台宽限秒数：退后台后可停留更短（判据②）。 */
        const val BG_GRACE_SEC = 30L

        /** 余量低于此秒数记临近锁定（判据④）。 */
        const val NEAR_EXPIRY_SEC = 30L

        /** 毫秒 / 秒换算。 */
        const val SECOND_MS = 1000L

        /** 无活动时刻标记。 */
        const val NO_ACTIVITY_MS = -1L
    }

    /** 当前时效快照（不可变，外部只读）。 */
    var state: TimeoutState = TimeoutState(
        locked = false,
        remainingGraceSec = 0L,
        inBackground = false,
        lastActivityMs = NO_ACTIVITY_MS,
        reason = TimeoutReason.NO_ACTIVITY,
        tickCount = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: LocktimeoutStage = LocktimeoutStage.Empty
        private set

    /** 异常说明；常规态为空串，不用 null 兜底。 */
    var reasonText: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: LocktimeoutMark = LocktimeoutMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: LocktimeoutStats = LocktimeoutStats.Empty
        private set

    /** 上次活动时刻毫秒戳；-1 表示尚无活动。 */
    private var lastActivityMs: Long = NO_ACTIVITY_MS

    /** 是否处于后台。 */
    private var inBackground: Boolean = false

    /** 是否已置重锁。 */
    private var locked: Boolean = false

    /** 最近一次结论原因码。 */
    private var reason: TimeoutReason = TimeoutReason.NO_ACTIVITY

    /** 累计时效评估次数。 */
    private var ticks: Int = 0

    /** 最近一次评估剩余毫秒；已锁或无活动为 0。 */
    private var remainingMs: Long = 0L

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: LocktimeoutEvent): TimeoutState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is LocktimeoutEvent.Activity -> onActivity(event.nowMs)
            is LocktimeoutEvent.SwitchForeground -> onSwitchForeground(event.nowMs)
            is LocktimeoutEvent.SwitchBackground -> onSwitchBackground(event.nowMs)
            is LocktimeoutEvent.Poll -> onPoll(event.nowMs)
            is LocktimeoutEvent.RelockNow -> onRelockNow(event.nowMs)
            is LocktimeoutEvent.Reset -> onReset()
        }
    }

    private fun onActivity(nowMs: Long): TimeoutState {
        if (stage == LocktimeoutStage.Failed) {
            return reject(TimeoutReason.CLOCK_SKEW, "锁定态拒绝活动上报")
        }
        if (isSkew(nowMs)) {
            return fail("当前时刻 $nowMs 早于上次活动 $lastActivityMs")
        }
        lastActivityMs = nowMs
        inBackground = false
        locked = false
        remainingMs = GRACE_SEC * SECOND_MS
        reason = TimeoutReason.OK
        reasonText = ""
        lastMark = LocktimeoutMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSwitchForeground(nowMs: Long): TimeoutState {
        if (stage == LocktimeoutStage.Failed) {
            return reject(TimeoutReason.CLOCK_SKEW, "锁定态拒绝切换")
        }
        if (isSkew(nowMs)) {
            return fail("切前台时刻 $nowMs 早于上次活动 $lastActivityMs")
        }
        inBackground = false
        stats = stats.copy(backgroundSwitchCount = stats.backgroundSwitchCount + 1)
        evaluate(nowMs)
        refreshStage()
        return publish()
    }

    private fun onSwitchBackground(nowMs: Long): TimeoutState {
        if (stage == LocktimeoutStage.Failed) {
            return reject(TimeoutReason.CLOCK_SKEW, "锁定态拒绝切换")
        }
        if (isSkew(nowMs)) {
            return fail("切后台时刻 $nowMs 早于上次活动 $lastActivityMs")
        }
        inBackground = true
        stats = stats.copy(backgroundSwitchCount = stats.backgroundSwitchCount + 1)
        evaluate(nowMs)
        refreshStage()
        return publish()
    }

    private fun onPoll(nowMs: Long): TimeoutState {
        ticks += 1
        if (stage == LocktimeoutStage.Failed) {
            return reject(TimeoutReason.CLOCK_SKEW, "锁定态拒绝轮询")
        }
        stats = stats.copy(pollCount = stats.pollCount + 1)
        evaluate(nowMs)
        refreshStage()
        return publish()
    }

    private fun onRelockNow(nowMs: Long): TimeoutState {
        if (stage == LocktimeoutStage.Failed) {
            return reject(TimeoutReason.CLOCK_SKEW, "锁定态拒绝重锁")
        }
        locked = true
        remainingMs = 0L
        reason = TimeoutReason.LOCKED
        reasonText = "立即重锁于 $nowMs"
        lastMark = LocktimeoutMark.DEGRADED
        stats = stats.copy(lockedCount = stats.lockedCount + 1)
        refreshStage()
        return publish()
    }

    /** 按当前时刻评估时效，不刷新活动时刻。 */
    private fun evaluate(nowMs: Long) {
        if (lastActivityMs == NO_ACTIVITY_MS) {
            locked = false
            remainingMs = 0L
            reason = TimeoutReason.NO_ACTIVITY
            return
        }
        if (isSkew(nowMs)) {
            fail("评估时刻 $nowMs 早于上次活动 $lastActivityMs")
            return
        }
        val elapsedMs = nowMs - lastActivityMs
        val graceSec = if (inBackground) BG_GRACE_SEC else GRACE_SEC
        val graceMs = graceSec * SECOND_MS
        if (elapsedMs >= graceMs) {
            locked = true
            remainingMs = 0L
            reason = if (inBackground) TimeoutReason.BACKGROUND_LOCK else TimeoutReason.LOCKED
            stats = stats.copy(lockedCount = stats.lockedCount + 1)
        } else {
            locked = false
            remainingMs = graceMs - elapsedMs
            val remaining = remainingMs / SECOND_MS
            reason = if (remaining <= NEAR_EXPIRY_SEC) TimeoutReason.PENDING else TimeoutReason.OK
            stats = stats.copy(successCount = stats.successCount + 1)
        }
    }

    private fun isSkew(nowMs: Long): Boolean = lastActivityMs != NO_ACTIVITY_MS && nowMs < lastActivityMs

    private fun reject(code: TimeoutReason, text: String): TimeoutState {
        reason = code
        reasonText = text
        lastMark = LocktimeoutMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(text: String): TimeoutState {
        reason = TimeoutReason.CLOCK_SKEW
        reasonText = text
        stage = LocktimeoutStage.Failed
        lastMark = LocktimeoutMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        return publish()
    }

    private fun onReset(): TimeoutState {
        lastActivityMs = NO_ACTIVITY_MS
        inBackground = false
        locked = false
        remainingMs = 0L
        reason = TimeoutReason.NO_ACTIVITY
        ticks = 0
        stage = LocktimeoutStage.Empty
        reasonText = ""
        lastMark = LocktimeoutMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == LocktimeoutStage.Failed) {
            return
        }
        stage = when {
            lastActivityMs == NO_ACTIVITY_MS -> LocktimeoutStage.Empty
            locked || reason == TimeoutReason.PENDING -> LocktimeoutStage.Degraded
            else -> LocktimeoutStage.Ready
        }
    }

    private fun publish(): TimeoutState {
        state = TimeoutState(
            locked = locked,
            remainingGraceSec = remainingMs / SECOND_MS,
            inBackground = inBackground,
            lastActivityMs = lastActivityMs,
            reason = reason,
            tickCount = ticks,
        )
        return state
    }
}
