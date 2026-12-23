package io.legado.app.core.host.readingsession

import io.legado.app.core.host.readingsession.ReadingSessionStats
import io.legado.app.core.host.readingsession.SessionEvent
import io.legado.app.core.host.readingsession.SessionMark
import io.legado.app.core.host.readingsession.SessionStage
import io.legado.app.core.host.readingsession.SessionState

/**
 * 阅读会话状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - [SessionEvent.Begin] 已有开口会话时先把旧开口段结算进 activeMs，再以 atMs 开新段，计 rolled（判据①）；
 * - [SessionEvent.TurnPage] 在 paused 或未开始时被拒，不改翻页计数（判据②）；
 * - [SessionEvent.Pause] 结算开口段并置 paused；[SessionEvent.Resume] 重置计时起点；
 *   paused 态重复 Pause 幂等不改账（判据③）；
 * - [SessionEvent.End] 结算开口段、清 bookId，返回本次会话时长；无会话返回 0 且计 rejected（判据④）；
 * - activeMs 只增不减；atMs 回退 / 负值按 0 兜底并计 invalid（判据⑤）；
 * - 四态 Ready / Degraded(有 invalid/rolled) / Empty(无会话) / Failed(负时间戳)（判据⑥）。
 *
 * 边界兜底：无会话时 Pause / Resume / TurnPage / End 一律拒绝不崩；时间戳回退不产生负时长。
 */
class ReadingSessionHost {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: SessionState = SessionState.Empty
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SessionStage = SessionStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SessionMark = SessionMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingSessionStats = ReadingSessionStats.Empty
        private set

    private var bookId: String? = null
    private var startMs: Long = 0L
    private var activeMs: Long = 0L
    private var pagesTurned: Int = 0
    private var paused: Boolean = false
    private var hasSession: Boolean = false
    private var segmentStartMs: Long = 0L
    private var sessionBaseMs: Long = 0L

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SessionEvent): SessionState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = SessionMark.PLAIN
        return when (event) {
            is SessionEvent.Begin -> onBegin(event.bookId, event.atMs)
            SessionEvent.TurnPage -> onTurnPage()
            is SessionEvent.Pause -> onPause(event.atMs)
            is SessionEvent.Resume -> onResume(event.atMs)
            is SessionEvent.End -> onEndState(event.atMs)
            SessionEvent.Reset -> onReset()
        }
    }

    /** End 专用入口：返回本次会话时长（毫秒）；无会话返回 0。 */
    fun endSession(atMs: Long): Long {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = SessionMark.PLAIN
        val duration = onEnd(atMs)
        snapshot()
        return duration
    }

    private fun onBegin(bookId: String?, atMs: Long): SessionState {
        if (atMs < 0L) {
            stage = SessionStage.Failed
            reason = "时间戳为负：$atMs"
            lastMark = SessionMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return snapshot()
        }
        if (hasSession) {
            settleSegment(atMs)
            stats = stats.copy(rolledCount = stats.rolledCount + 1)
            lastMark = SessionMark.ROLLED
        }
        this.bookId = bookId
        startMs = atMs
        segmentStartMs = atMs
        sessionBaseMs = activeMs
        pagesTurned = 0
        paused = false
        hasSession = true
        stage = deriveStage()
        stats = stats.copy(successCount = stats.successCount + 1)
        return snapshot()
    }

    private fun onTurnPage(): SessionState {
        if (!hasSession || paused) {
            lastMark = SessionMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        pagesTurned += 1
        lastMark = SessionMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        return snapshot()
    }

    private fun onPause(atMs: Long): SessionState {
        if (!hasSession) {
            lastMark = SessionMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        if (atMs < 0L) {
            stage = SessionStage.Failed
            reason = "时间戳为负：$atMs"
            lastMark = SessionMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return snapshot()
        }
        if (paused) {
            lastMark = SessionMark.PLAIN
            return snapshot()
        }
        settleSegment(atMs)
        paused = true
        stage = deriveStage()
        stats = stats.copy(successCount = stats.successCount + 1)
        return snapshot()
    }

    private fun onResume(atMs: Long): SessionState {
        if (!hasSession) {
            lastMark = SessionMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        if (atMs < 0L) {
            stage = SessionStage.Failed
            reason = "时间戳为负：$atMs"
            lastMark = SessionMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return snapshot()
        }
        segmentStartMs = atMs
        paused = false
        stage = deriveStage()
        stats = stats.copy(successCount = stats.successCount + 1)
        return snapshot()
    }

    private fun onEndState(atMs: Long): SessionState {
        onEnd(atMs)
        return snapshot()
    }

    private fun onEnd(atMs: Long): Long {
        if (!hasSession) {
            lastMark = SessionMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return 0L
        }
        if (atMs < 0L) {
            stage = SessionStage.Failed
            reason = "时间戳为负：$atMs"
            lastMark = SessionMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            clearSession()
            return 0L
        }
        settleSegment(atMs)
        val duration = activeMs - sessionBaseMs
        clearSession()
        stage = deriveStage()
        stats = stats.copy(successCount = stats.successCount + 1)
        return if (duration < 0L) 0L else duration
    }

    private fun onReset(): SessionState {
        bookId = null
        startMs = 0L
        activeMs = 0L
        pagesTurned = 0
        paused = false
        hasSession = false
        segmentStartMs = 0L
        sessionBaseMs = 0L
        reason = null
        stage = SessionStage.Empty
        return snapshot()
    }

    /** 结算当前开口段：回退段按 0 计并计 invalid，不产生负时长（判据⑤）。 */
    private fun settleSegment(atMs: Long) {
        if (paused) {
            return
        }
        val delta = atMs - segmentStartMs
        if (delta < 0L) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = SessionMark.INVALID
        } else {
            activeMs += delta
        }
        segmentStartMs = atMs
    }

    private fun clearSession() {
        bookId = null
        startMs = 0L
        activeMs = 0L
        pagesTurned = 0
        paused = false
        hasSession = false
        segmentStartMs = 0L
        sessionBaseMs = 0L
    }

    private fun deriveStage(): SessionStage {
        if (reason != null) {
            return SessionStage.Failed
        }
        if (stats.invalidCount > 0 || stats.rolledCount > 0) {
            return SessionStage.Degraded
        }
        if (!hasSession) {
            return SessionStage.Empty
        }
        return SessionStage.Ready
    }

    private fun snapshot(): SessionState {
        state = SessionState(
            bookId = bookId,
            startMs = startMs,
            activeMs = activeMs,
            pagesTurned = pagesTurned,
            paused = paused,
        )
        return state
    }
}
