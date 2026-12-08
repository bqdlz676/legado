package io.legado.app.core.host.errorcopy

/** 最近一次事件的处置标记；收口标记封闭在本包内，不对外暴露动作。 */
enum class ErrorcopyMark {
    PLAIN,
    COMPOSED,
    DISMISSED,
    REJECTED,
}

/**
 * 错误文案装配器（纯 JVM，可单测）。
 *
 * 装配要点（对应派单判据）：
 * - 判据①：按类别给标题键，五类各有稳定命名空间；
 * - 判据②：第一次尝试给首次正文键，第二次给重试正文键；
 * - 判据③：第三次起给放弃正文键，并附带换源建议；
 * - 判据④：重试次数非法（小于 1）按首次兜底，计入非法次数，不给换源建议；
 * - 判据⑤：相邻同类别同次数装配计入 repeat，历史逐条保留；
 * - 判据⑥：Ready(已忽略) / Degraded(仍可重试) / Empty(未装配) / Failed(已建议换源)。
 */
class ErrorcopyHost {

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var hostState: ErrorcopyHostState = ErrorcopyHostState.Empty
        private set

    /** 当前不可变状态快照（外部只读）。 */
    var state: ErrorcopyState = emptyState()
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ErrorcopyStats = ErrorcopyStats.Empty
        private set

    /** 最近一次事件处置标记。 */
    var lastMark: ErrorcopyMark = ErrorcopyMark.PLAIN
        private set

    /** 最近一次装配的正文键（无则空串，不做 null 兜底）。 */
    var lastHint: String = ""
        private set

    private val history: MutableList<CopyBundle> = mutableListOf()
    private var dismissed: Boolean = false

    /** 事件入口：每条事件先计入装配总数（Dismiss / Reset 不计），再分发。 */
    fun dispatch(event: ErrorcopyEvent): ErrorcopyState {
        return when (event) {
            is ErrorcopyEvent.Compose -> onCompose(event.kind, event.attempt, event.nowMs)
            ErrorcopyEvent.Dismiss -> onDismiss()
            ErrorcopyEvent.Reset -> onReset()
        }
    }

    private fun onCompose(kind: CopyKind, attempt: Int, nowMs: Long): ErrorcopyState {
        val invalid = attempt < 1
        val bucket = if (invalid) 1 else attempt
        val bundle = compose(kind, attempt, invalid, nowMs)
        history.add(bundle)
        stats = stats.copy(composedTotal = stats.composedTotal + 1)
        when {
            invalid -> stats = stats.copy(invalidAttemptCount = stats.invalidAttemptCount + 1)
            bucket == 1 -> stats = stats.copy(firstCount = stats.firstCount + 1)
            bucket == 2 -> stats = stats.copy(secondCount = stats.secondCount + 1)
            else -> stats = stats.copy(laterCount = stats.laterCount + 1)
        }
        if (bundle.switchSource) {
            stats = stats.copy(switchSourceCount = stats.switchSourceCount + 1)
        }
        if (history.size >= 2 && history[history.size - 2].kind == bundle.kind &&
            history[history.size - 2].attempt == bundle.attempt
        ) {
            stats = stats.copy(repeatCount = stats.repeatCount + 1)
        }
        dismissed = false
        lastMark = ErrorcopyMark.COMPOSED
        lastHint = bundle.bodyKey
        refreshHostState()
        return snapshot()
    }

    /** 类别 → 标题键与正文键；第三次起换源建议置真。raw 为原始次数，仅作留痕。 */
    private fun compose(kind: CopyKind, raw: Int, invalid: Boolean, nowMs: Long): CopyBundle {
        val slug = slugOf(kind)
        val titleKey = "copy.$slug.title"
        if (invalid) {
            return CopyBundle(
                kind = kind,
                titleKey = titleKey,
                bodyKey = "copy.invalid.body",
                switchSource = false,
                attempt = raw,
                atMs = nowMs,
            )
        }
        val bodyKey = when (raw) {
            1 -> "copy.$slug.body.first"
            2 -> "copy.$slug.body.retry"
            else -> "copy.$slug.body.giveup"
        }
        val switchSource = raw >= 3
        return CopyBundle(
            kind = kind,
            titleKey = titleKey,
            bodyKey = bodyKey,
            switchSource = switchSource,
            attempt = raw,
            atMs = nowMs,
        )
    }

    private fun slugOf(kind: CopyKind): String = when (kind) {
        CopyKind.NETWORK -> "net"
        CopyKind.SOURCE_RULE -> "rule"
        CopyKind.PARSE -> "parse"
        CopyKind.FILE -> "file"
        CopyKind.UNKNOWN -> "unknown"
    }

    private fun onDismiss(): ErrorcopyState {
        if (history.isEmpty()) {
            lastMark = ErrorcopyMark.REJECTED
            lastHint = "nothing-to-dismiss"
            refreshHostState()
            return snapshot()
        }
        dismissed = true
        stats = stats.copy(dismissedCount = stats.dismissedCount + 1)
        lastMark = ErrorcopyMark.DISMISSED
        lastHint = "dismissed"
        refreshHostState()
        return snapshot()
    }

    private fun onReset(): ErrorcopyState {
        history.clear()
        dismissed = false
        lastMark = ErrorcopyMark.PLAIN
        lastHint = ""
        refreshHostState()
        return snapshot()
    }

    /** 判据⑥：已忽略为 Ready；建议换源为 Failed；其余可重试为 Degraded；无记录为空。 */
    private fun refreshHostState() {
        if (history.isEmpty()) {
            hostState = ErrorcopyHostState.Empty
            return
        }
        hostState = when {
            dismissed -> ErrorcopyHostState.Ready
            history.last().switchSource -> ErrorcopyHostState.Failed
            else -> ErrorcopyHostState.Degraded
        }
    }

    private fun snapshot(): ErrorcopyState {
        state = ErrorcopyState(
            latest = history.lastOrNull() ?: placeholderBundle(),
            history = history.toList(),
        )
        return state
    }

    private fun placeholderBundle(): CopyBundle = CopyBundle(
        kind = CopyKind.UNKNOWN,
        titleKey = "",
        bodyKey = "",
        switchSource = false,
        attempt = 0,
        atMs = 0L,
    )

    private fun emptyState(): ErrorcopyState = ErrorcopyState(
        latest = placeholderBundle(),
        history = emptyList(),
    )
}
