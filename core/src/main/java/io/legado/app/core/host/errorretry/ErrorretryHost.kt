package io.legado.app.core.host.errorretry

/** 最近一次事件的处置标记；收口标记封闭在本包内，不对外暴露动作。 */
enum class ErrorretryMark {
    PLAIN,
    PLANNED,
    CANCELED,
    REJECTED,
}

/**
 * 重试策略规划器（纯 JVM，可单测）。
 *
 * 策略要点（对应派单判据）：
 * - 判据①：网络类可重试，退避序列 500/1500/3000 毫秒，最大 3 次；
 * - 判据②：解析类可重试，退避序列 200/600 毫秒，最大 2 次；
 * - 判据③：源规则 / 文件 / 未知类不可重试，退避序列为空，给替代动作；
 * - 判据④：不可重试类的替代动作分别为换源 / 重选文件 / 人工复核；
 * - 判据⑤：相邻同类别策略计入 repeat，历史逐条保留；
 * - 判据⑥：Ready(已取消) / Degraded(可重试) / Empty(未规划) / Failed(不可重试)。
 */
class ErrorretryHost {

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var hostState: ErrorretryHostState = ErrorretryHostState.Empty
        private set

    /** 当前不可变状态快照（外部只读）。 */
    var state: ErrorretryState = emptyState()
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ErrorretryStats = ErrorretryStats.Empty
        private set

    /** 最近一次事件处置标记。 */
    var lastMark: ErrorretryMark = ErrorretryMark.PLAIN
        private set

    /** 最近一次替代动作（无则空串，不做 null 兜底）。 */
    var lastHint: String = ""
        private set

    private val history: MutableList<PolicyRecord> = mutableListOf()
    private var cancelled: Boolean = false

    /** 事件入口：每条事件先计入规划总数（Cancel / Reset 不计），再分发。 */
    fun dispatch(event: ErrorretryEvent): ErrorretryState {
        return when (event) {
            is ErrorretryEvent.Plan -> onPlan(event.kind, event.nowMs)
            ErrorretryEvent.Cancel -> onCancel()
            ErrorretryEvent.Reset -> onReset()
        }
    }

    private fun onPlan(kind: RetryKind, nowMs: Long): ErrorretryState {
        val record = plan(kind, nowMs)
        history.add(record)
        stats = stats.copy(plannedTotal = stats.plannedTotal + 1)
        if (record.retryable) {
            stats = stats.copy(retryableCount = stats.retryableCount + 1)
            stats = stats.copy(backoffEntryTotal = stats.backoffEntryTotal + record.backoffMs.size)
        } else {
            stats = stats.copy(nonRetryableCount = stats.nonRetryableCount + 1)
            stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
        }
        if (history.size >= 2 && history[history.size - 2].kind == record.kind) {
            stats = stats.copy(repeatCount = stats.repeatCount + 1)
        }
        cancelled = false
        lastMark = ErrorretryMark.PLANNED
        lastHint = record.fallbackAction
        refreshHostState()
        return snapshot()
    }

    /** 类别 → 可重试标记、退避序列、最大次数与替代动作。 */
    private fun plan(kind: RetryKind, nowMs: Long): PolicyRecord = when (kind) {
        RetryKind.NETWORK -> PolicyRecord(
            kind = kind,
            retryable = true,
            backoffMs = listOf(500L, 1500L, 3000L),
            maxAttempts = 3,
            fallbackAction = "retry-download",
            atMs = nowMs,
        )
        RetryKind.PARSE -> PolicyRecord(
            kind = kind,
            retryable = true,
            backoffMs = listOf(200L, 600L),
            maxAttempts = 2,
            fallbackAction = "reload-chapter",
            atMs = nowMs,
        )
        RetryKind.SOURCE_RULE -> PolicyRecord(
            kind = kind,
            retryable = false,
            backoffMs = emptyList(),
            maxAttempts = 0,
            fallbackAction = "switch-source",
            atMs = nowMs,
        )
        RetryKind.FILE -> PolicyRecord(
            kind = kind,
            retryable = false,
            backoffMs = emptyList(),
            maxAttempts = 0,
            fallbackAction = "reselect-file",
            atMs = nowMs,
        )
        RetryKind.UNKNOWN -> PolicyRecord(
            kind = kind,
            retryable = false,
            backoffMs = emptyList(),
            maxAttempts = 0,
            fallbackAction = "manual-review",
            atMs = nowMs,
        )
    }

    private fun onCancel(): ErrorretryState {
        if (history.isEmpty() || !history.last().retryable) {
            lastMark = ErrorretryMark.REJECTED
            lastHint = "nothing-to-cancel"
            refreshHostState()
            return snapshot()
        }
        cancelled = true
        stats = stats.copy(canceledCount = stats.canceledCount + 1)
        lastMark = ErrorretryMark.CANCELED
        lastHint = "canceled"
        refreshHostState()
        return snapshot()
    }

    private fun onReset(): ErrorretryState {
        history.clear()
        cancelled = false
        lastMark = ErrorretryMark.PLAIN
        lastHint = ""
        refreshHostState()
        return snapshot()
    }

    /** 判据⑥：已取消为 Ready；可重试为 Degraded；无记录为空；不可重试为 Failed。 */
    private fun refreshHostState() {
        if (history.isEmpty()) {
            hostState = ErrorretryHostState.Empty
            return
        }
        hostState = when {
            cancelled -> ErrorretryHostState.Ready
            history.last().retryable -> ErrorretryHostState.Degraded
            else -> ErrorretryHostState.Failed
        }
    }

    private fun snapshot(): ErrorretryState {
        state = ErrorretryState(
            latest = history.lastOrNull() ?: placeholderRecord(),
            history = history.toList(),
        )
        return state
    }

    private fun placeholderRecord(): PolicyRecord = PolicyRecord(
        kind = RetryKind.UNKNOWN,
        retryable = false,
        backoffMs = emptyList(),
        maxAttempts = 0,
        fallbackAction = "",
        atMs = 0L,
    )

    private fun emptyState(): ErrorretryState = ErrorretryState(
        latest = placeholderRecord(),
        history = emptyList(),
    )
}
