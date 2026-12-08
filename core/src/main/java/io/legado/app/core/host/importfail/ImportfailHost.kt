package io.legado.app.core.host.importfail

/** 最近一次事件的处置标记；收口标记封闭在本包内，不对外暴露动作。 */
enum class ImportfailMark {
    PLAIN,
    ATTRIBUTED,
    DISMISSED,
    REJECTED,
}

/**
 * 失败归因迁移器（纯 JVM，可单测）。
 *
 * 归因要点（对应派单判据）：
 * - 判据①：登记错误码映射到类目、原因键、可重试标记与建议动作；
 * - 判据②：可重试错误（网络类、可恢复截断）回 Degraded；
 * - 判据③：不可重试错误（损坏、权限、结构、容量）回 Failed；
 * - 判据④：未登记错误码兜底 UNKNOWN，原因键 fail.unknown，建议人工复核；
 * - 判据⑤：相邻重复错误码计入 repeat，历史逐条保留；
 * - 判据⑥：Ready(已忽略) / Degraded(可重试) / Empty(未归因) / Failed(不可重试或未知)。
 */
class ImportfailHost {

    /** 宿主显式状态：Ready / Degraded / Empty / Failed；外露给接线侧判定，不在 Host 内部隐式流转。 */
    var hostState: ImportfailHostState = ImportfailHostState.Empty
        private set

    /** 当前不可变状态快照（外部只读）；快照每次现取不可变，防止内部历史被外部引用旁路修改。 */
    var state: ImportfailState = emptyState()
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ImportfailStats = ImportfailStats.Empty
        private set

    /** 最近一次事件处置标记；随事件留痕，便于观测归因与忽略走向。 */
    var lastMark: ImportfailMark = ImportfailMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串，不做 null 兜底）；空串占位避免调用方判空。 */
    var lastHint: String = ""
        private set

    private val history: MutableList<FailRecord> = mutableListOf()
    private var dismissed: Boolean = false

    /** 事件入口：每条事件先计入归因总数（Dismiss / Reset 不计），再分发。 */
    fun dispatch(event: ImportfailEvent): ImportfailState {
        return when (event) {
            is ImportfailEvent.Attribute -> onAttribute(event.code, event.detail, event.nowMs)
            ImportfailEvent.Dismiss -> onDismiss()
            ImportfailEvent.Reset -> onReset()
        }
    }

    private fun onAttribute(code: String, detail: String, nowMs: Long): ImportfailState {
        val record = map(code, detail, nowMs)
        history.add(record)
        stats = stats.copy(attributedTotal = stats.attributedTotal + 1)
        if (record.retryable) {
            stats = stats.copy(retryableCount = stats.retryableCount + 1)
        } else {
            stats = stats.copy(fatalCount = stats.fatalCount + 1)
        }
        if (record.category == FailCategory.UNKNOWN) {
            stats = stats.copy(unknownCodeCount = stats.unknownCodeCount + 1)
        }
        if (history.size >= 2 && history[history.size - 2].code == record.code) {
            stats = stats.copy(repeatCount = stats.repeatCount + 1)
        }
        dismissed = false
        lastMark = ImportfailMark.ATTRIBUTED
        lastHint = record.reasonKey
        refreshHostState()
        return snapshot()
    }

    /** 错误码 → 归因结论；未登记码兜底 UNKNOWN。 */
    private fun map(code: String, detail: String, nowMs: Long): FailRecord = when (code) {
        "NET_TIMEOUT" -> FailRecord(
            code = code,
            category = FailCategory.NETWORK,
            reasonKey = "fail.network.timeout",
            retryable = true,
            action = "retry-download",
            detail = detail,
            atMs = nowMs,
        )
        "NET_OFFLINE" -> FailRecord(
            code = code,
            category = FailCategory.NETWORK,
            reasonKey = "fail.network.offline",
            retryable = true,
            action = "check-network",
            detail = detail,
            atMs = nowMs,
        )
        "FILE_TRUNCATED" -> FailRecord(
            code = code,
            category = FailCategory.FILE_CORRUPT,
            reasonKey = "fail.file.truncated",
            retryable = true,
            action = "reselect-file",
            detail = detail,
            atMs = nowMs,
        )
        "FILE_CORRUPT" -> FailRecord(
            code = code,
            category = FailCategory.FILE_CORRUPT,
            reasonKey = "fail.file.corrupt",
            retryable = false,
            action = "re-export-source",
            detail = detail,
            atMs = nowMs,
        )
        "ENC_GUESS_FAIL" -> FailRecord(
            code = code,
            category = FailCategory.ENCODING,
            reasonKey = "fail.encoding.guess",
            retryable = false,
            action = "manual-convert",
            detail = detail,
            atMs = nowMs,
        )
        "PERMISSION_DENIED" -> FailRecord(
            code = code,
            category = FailCategory.PERMISSION,
            reasonKey = "fail.permission.denied",
            retryable = false,
            action = "grant-access",
            detail = detail,
            atMs = nowMs,
        )
        "SCHEMA_MISMATCH" -> FailRecord(
            code = code,
            category = FailCategory.SCHEMA,
            reasonKey = "fail.schema.mismatch",
            retryable = false,
            action = "upgrade-app",
            detail = detail,
            atMs = nowMs,
        )
        "DISK_FULL" -> FailRecord(
            code = code,
            category = FailCategory.CAPACITY,
            reasonKey = "fail.capacity.diskfull",
            retryable = false,
            action = "free-space",
            detail = detail,
            atMs = nowMs,
        )
        else -> FailRecord(
            code = code,
            category = FailCategory.UNKNOWN,
            reasonKey = "fail.unknown",
            retryable = false,
            action = "manual-review",
            detail = detail,
            atMs = nowMs,
        )
    }

    private fun onDismiss(): ImportfailState {
        if (history.isEmpty()) {
            lastMark = ImportfailMark.REJECTED
            lastHint = "nothing-to-dismiss"
            refreshHostState()
            return snapshot()
        }
        dismissed = true
        stats = stats.copy(dismissedCount = stats.dismissedCount + 1)
        lastMark = ImportfailMark.DISMISSED
        lastHint = "dismissed"
        refreshHostState()
        return snapshot()
    }

    private fun onReset(): ImportfailState {
        history.clear()
        dismissed = false
        lastMark = ImportfailMark.PLAIN
        lastHint = ""
        refreshHostState()
        return snapshot()
    }

    /** 判据⑥：已忽略为 Ready；可重试为 Degraded；无记录为空；其余 Failed。 */
    private fun refreshHostState() {
        if (history.isEmpty()) {
            hostState = ImportfailHostState.Empty
            return
        }
        hostState = when {
            dismissed -> ImportfailHostState.Ready
            history.last().retryable -> ImportfailHostState.Degraded
            else -> ImportfailHostState.Failed
        }
    }

    private fun snapshot(): ImportfailState {
        state = ImportfailState(
            latest = history.lastOrNull() ?: placeholderRecord(),
            history = history.toList(),
        )
        return state
    }

    private fun placeholderRecord(): FailRecord = FailRecord(
        code = "",
        category = FailCategory.UNKNOWN,
        reasonKey = "",
        retryable = false,
        action = "none",
        detail = "",
        atMs = 0L,
    )

    private fun emptyState(): ImportfailState = ImportfailState(
        latest = placeholderRecord(),
        history = emptyList(),
    )
}
