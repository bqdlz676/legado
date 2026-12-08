package io.legado.app.core.host.errorclass

/** 最近一次事件的处置标记；收口标记封闭在本包内，不对外暴露动作。 */
enum class ErrorclassMark {
    PLAIN,
    CLASSIFIED,
    DISMISSED,
    REJECTED,
}

/**
 * 错误分类迁移器（纯 JVM，可单测）。
 *
 * 归类要点（对应派单判据）：
 * - 判据①：登记错误码直录到五类之一，置信档 HIGH；
 * - 判据②：错误码未登记时按消息关键词归到网络/源规则/解析/文件，置信档 MEDIUM；
 * - 判据③：错误码与关键词均未命中兜底 UNKNOWN，置信档 LOW；
 * - 判据④：消息为空不影响错误码直录；错误码为空时退化为关键词扫描；
 * - 判据⑤：相邻重复错误码计入 repeat，历史逐条保留；
 * - 判据⑥：Ready(已忽略) / Degraded(非未知类) / Empty(未分类) / Failed(兜底未知)。
 */
class ErrorclassHost {

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var hostState: ErrorclassHostState = ErrorclassHostState.Empty
        private set

    /** 当前不可变状态快照（外部只读）。 */
    var state: ErrorclassState = emptyState()
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ErrorclassStats = ErrorclassStats.Empty
        private set

    /** 最近一次事件处置标记。 */
    var lastMark: ErrorclassMark = ErrorclassMark.PLAIN
        private set

    /** 最近一次命中的归类键（无则空串，不做 null 兜底）。 */
    var lastHint: String = ""
        private set

    private val history: MutableList<ClassRecord> = mutableListOf()
    private var dismissed: Boolean = false

    /** 事件入口：每条事件先计入分类总数（Dismiss / Reset 不计），再分发。 */
    fun dispatch(event: ErrorclassEvent): ErrorclassState {
        return when (event) {
            is ErrorclassEvent.Classify -> onClassify(event.code, event.message, event.nowMs)
            ErrorclassEvent.Dismiss -> onDismiss()
            ErrorclassEvent.Reset -> onReset()
        }
    }

    private fun onClassify(code: String, message: String, nowMs: Long): ErrorclassState {
        val record = classify(code, message, nowMs)
        history.add(record)
        stats = stats.copy(total = stats.total + 1)
        stats = when (record.kind) {
            FaultKind.NETWORK -> stats.copy(networkCount = stats.networkCount + 1)
            FaultKind.SOURCE_RULE -> stats.copy(ruleCount = stats.ruleCount + 1)
            FaultKind.PARSE -> stats.copy(parseCount = stats.parseCount + 1)
            FaultKind.FILE -> stats.copy(fileCount = stats.fileCount + 1)
            FaultKind.UNKNOWN -> stats.copy(unknownCount = stats.unknownCount + 1)
        }
        if (record.confidence == Confidence.MEDIUM) {
            stats = stats.copy(keywordCount = stats.keywordCount + 1)
        }
        if (history.size >= 2 && history[history.size - 2].code == record.code) {
            stats = stats.copy(repeatCount = stats.repeatCount + 1)
        }
        dismissed = false
        lastMark = ErrorclassMark.CLASSIFIED
        lastHint = record.matchedKey
        refreshHostState()
        return snapshot()
    }

    /** 错误码直录优先；落空再扫消息关键词；再落空兜底未知。 */
    private fun classify(code: String, message: String, nowMs: Long): ClassRecord {
        val direct = directKind(code)
        if (direct != null) {
            return ClassRecord(
                code = code,
                message = message,
                kind = direct,
                confidence = Confidence.HIGH,
                matchedKey = code,
                atMs = nowMs,
            )
        }
        val keyword = matchKeyword(message)
        if (keyword != null) {
            return ClassRecord(
                code = code,
                message = message,
                kind = keyword.kind,
                confidence = Confidence.MEDIUM,
                matchedKey = keyword.text,
                atMs = nowMs,
            )
        }
        return ClassRecord(
            code = code,
            message = message,
            kind = FaultKind.UNKNOWN,
            confidence = Confidence.LOW,
            matchedKey = "none",
            atMs = nowMs,
        )
    }

    /** 登记错误码 → 类目；未登记返回 null 交给关键词扫描。 */
    private fun directKind(code: String): FaultKind? = when (code) {
        "NET_TIMEOUT", "NET_OFFLINE", "NET_5XX" -> FaultKind.NETWORK
        "RULE_MISSING", "RULE_EMPTY_SELECTOR", "RULE_REGEX_BAD" -> FaultKind.SOURCE_RULE
        "PARSE_EMPTY_BODY", "PARSE_DECODE_FAIL", "PARSE_STRUCT_MISMATCH" -> FaultKind.PARSE
        "FILE_TRUNCATED", "FILE_PERMISSION", "FILE_NOT_FOUND" -> FaultKind.FILE
        else -> null
    }

    /** 消息关键词扫描；按网络→源规则→解析→文件顺序首中即归。 */
    private fun matchKeyword(message: String): KeywordHit? {
        val text = message.lowercase()
        val network = listOf("network", "offline", "timeout", "网络", "连接")
        val rule = listOf("rule", "selector", "规则", "书源")
        val parse = listOf("parse", "decode", "解析", "正则")
        val file = listOf("file", "truncated", "文件", "磁盘")
        network.firstOrNull { text.contains(it) }?.let { return KeywordHit(FaultKind.NETWORK, it) }
        rule.firstOrNull { text.contains(it) }?.let { return KeywordHit(FaultKind.SOURCE_RULE, it) }
        parse.firstOrNull { text.contains(it) }?.let { return KeywordHit(FaultKind.PARSE, it) }
        file.firstOrNull { text.contains(it) }?.let { return KeywordHit(FaultKind.FILE, it) }
        return null
    }

    private fun onDismiss(): ErrorclassState {
        if (history.isEmpty()) {
            lastMark = ErrorclassMark.REJECTED
            lastHint = "nothing-to-dismiss"
            refreshHostState()
            return snapshot()
        }
        dismissed = true
        stats = stats.copy(dismissedCount = stats.dismissedCount + 1)
        lastMark = ErrorclassMark.DISMISSED
        lastHint = "dismissed"
        refreshHostState()
        return snapshot()
    }

    private fun onReset(): ErrorclassState {
        history.clear()
        dismissed = false
        lastMark = ErrorclassMark.PLAIN
        lastHint = ""
        refreshHostState()
        return snapshot()
    }

    /** 判据⑥：已忽略为 Ready；非未知类为 Degraded；无记录为空；兜底未知为 Failed。 */
    private fun refreshHostState() {
        if (history.isEmpty()) {
            hostState = ErrorclassHostState.Empty
            return
        }
        hostState = when {
            dismissed -> ErrorclassHostState.Ready
            history.last().kind == FaultKind.UNKNOWN -> ErrorclassHostState.Failed
            else -> ErrorclassHostState.Degraded
        }
    }

    private fun snapshot(): ErrorclassState {
        state = ErrorclassState(
            latest = history.lastOrNull() ?: placeholderRecord(),
            history = history.toList(),
        )
        return state
    }

    private fun placeholderRecord(): ClassRecord = ClassRecord(
        code = "",
        message = "",
        kind = FaultKind.UNKNOWN,
        confidence = Confidence.LOW,
        matchedKey = "",
        atMs = 0L,
    )

    private fun emptyState(): ErrorclassState = ErrorclassState(
        latest = placeholderRecord(),
        history = emptyList(),
    )

    private data class KeywordHit(val kind: FaultKind, val text: String)
}
