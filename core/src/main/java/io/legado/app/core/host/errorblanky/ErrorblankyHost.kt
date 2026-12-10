package io.legado.app.core.host.errorblanky

/** 最近一次事件的处置标记；与公开只读属性同可见性，避免私有类型外泄。 */
enum class ErrorblankyMark {
    PLAIN,
    ASSEMBLED,
    DISMISSED,
    REJECTED,
}

/**
 * 兜底装配器（纯 JVM，可单测）。
 *
 * 兜底要点（对应派单判据）：
 * - 判据①：错误码缺失给缺码通用文案键，上报建议 report-code；
 * - 判据②：消息为空给空消息通用文案键，上报建议 report-message；
 * - 判据③：类别未命中给未分类通用文案键，上报建议 report-stack；
 * - 判据④：缺码优先于空消息，空消息优先于未分类；信息齐全走常规透传；
 * - 判据⑤：相邻同情形装配计入 repeat，历史逐条保留；
 * - 判据⑥：Ready(已忽略) / Degraded(轻量兜底或透传) / Empty(未装配) / Failed(重度兜底)。
 */
class ErrorblankyHost {

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var hostState: ErrorblankyHostState = ErrorblankyHostState.Empty
        private set

    /** 当前不可变状态快照（外部只读）。 */
    var state: ErrorblankyState = emptyState()
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ErrorblankyStats = ErrorblankyStats.Empty
        private set

    /** 最近一次事件处置标记。 */
    var lastMark: ErrorblankyMark = ErrorblankyMark.PLAIN
        private set

    /** 最近一次上报建议（无则空串，不做 null 兜底）。 */
    var lastHint: String = ""
        private set

    private val history: MutableList<BlankRecord> = mutableListOf()
    private var dismissed: Boolean = false

    /** 事件入口：每条事件先计入装配总数（Dismiss / Reset 不计），再分发。 */
    fun dispatch(event: ErrorblankyEvent): ErrorblankyState {
        return when (event) {
            is ErrorblankyEvent.Assemble -> onAssemble(event.kindKnown, event.code, event.message, event.nowMs)
            ErrorblankyEvent.Dismiss -> onDismiss()
            ErrorblankyEvent.Reset -> onReset()
        }
    }

    private fun onAssemble(kindKnown: Boolean, code: String, message: String, nowMs: Long): ErrorblankyState {
        val record = assemble(kindKnown, code, message, nowMs)
        history.add(record)
        stats = stats.copy(assembledTotal = stats.assembledTotal + 1)
        stats = when (record.case) {
            BlankCase.UNCLASSIFIED -> stats.copy(unclassifiedCount = stats.unclassifiedCount + 1)
            BlankCase.MISSING_CODE -> stats.copy(missingCodeCount = stats.missingCodeCount + 1)
            BlankCase.EMPTY_MESSAGE -> stats.copy(emptyMessageCount = stats.emptyMessageCount + 1)
            BlankCase.PASS -> stats.copy(passCount = stats.passCount + 1)
        }
        if (record.reportSuggestion != "none") {
            stats = stats.copy(reportCount = stats.reportCount + 1)
        }
        if (history.size >= 2 && history[history.size - 2].case == record.case) {
            stats = stats.copy(repeatCount = stats.repeatCount + 1)
        }
        dismissed = false
        lastMark = ErrorblankyMark.ASSEMBLED
        lastHint = record.reportSuggestion
        refreshHostState()
        return snapshot()
    }

    /** 按缺码 → 空消息 → 未命中 → 透传的优先级归情形并给文案键。 */
    private fun assemble(kindKnown: Boolean, code: String, message: String, nowMs: Long): BlankRecord {
        val codeBlank = code.trim().isEmpty()
        val msgBlank = message.trim().isEmpty()
        val case = when {
            codeBlank -> BlankCase.MISSING_CODE
            msgBlank -> BlankCase.EMPTY_MESSAGE
            !kindKnown -> BlankCase.UNCLASSIFIED
            else -> BlankCase.PASS
        }
        val titleKey: String
        val bodyKey: String
        val report: String
        when (case) {
            BlankCase.MISSING_CODE -> {
                titleKey = "blank.code.missing.title"
                bodyKey = "blank.code.missing.body"
                report = "report-code"
            }
            BlankCase.EMPTY_MESSAGE -> {
                titleKey = "blank.message.empty.title"
                bodyKey = "blank.message.empty.body"
                report = "report-message"
            }
            BlankCase.UNCLASSIFIED -> {
                titleKey = "blank.unclassified.title"
                bodyKey = "blank.unclassified.body"
                report = "report-stack"
            }
            BlankCase.PASS -> {
                titleKey = "blank.pass.title"
                bodyKey = "blank.pass.body"
                report = "none"
            }
        }
        return BlankRecord(
            case = case,
            titleKey = titleKey,
            bodyKey = bodyKey,
            reportSuggestion = report,
            atMs = nowMs,
        )
    }

    private fun onDismiss(): ErrorblankyState {
        if (history.isEmpty()) {
            lastMark = ErrorblankyMark.REJECTED
            lastHint = "nothing-to-dismiss"
            refreshHostState()
            return snapshot()
        }
        dismissed = true
        stats = stats.copy(dismissedCount = stats.dismissedCount + 1)
        lastMark = ErrorblankyMark.DISMISSED
        lastHint = "dismissed"
        refreshHostState()
        return snapshot()
    }

    private fun onReset(): ErrorblankyState {
        history.clear()
        dismissed = false
        lastMark = ErrorblankyMark.PLAIN
        lastHint = ""
        refreshHostState()
        return snapshot()
    }

    /** 判据⑥：已忽略为 Ready；重度兜底为 Failed；轻量兜底或透传为 Degraded；无记录为空。 */
    private fun refreshHostState() {
        if (history.isEmpty()) {
            hostState = ErrorblankyHostState.Empty
            return
        }
        val latestCase = history.last().case
        hostState = when {
            dismissed -> ErrorblankyHostState.Ready
            latestCase == BlankCase.UNCLASSIFIED || latestCase == BlankCase.MISSING_CODE -> {
                ErrorblankyHostState.Failed
            }
            else -> ErrorblankyHostState.Degraded
        }
    }

    private fun snapshot(): ErrorblankyState {
        state = ErrorblankyState(
            latest = history.lastOrNull() ?: placeholderRecord(),
            history = history.toList(),
        )
        return state
    }

    private fun placeholderRecord(): BlankRecord = BlankRecord(
        case = BlankCase.PASS,
        titleKey = "",
        bodyKey = "",
        reportSuggestion = "",
        atMs = 0L,
    )

    private fun emptyState(): ErrorblankyState = ErrorblankyState(
        latest = placeholderRecord(),
        history = emptyList(),
    )
}
