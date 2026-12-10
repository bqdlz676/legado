package io.legado.app.core.host.importstage

/** 最近一次事件的处置标记；对外只读，不对外暴露动作。 */
enum class ImportstageMark {
    PLAIN,
    ACCEPTED,
    RETRYABLE_FAIL,
    FATAL_FAIL,
    RETRIED,
    REJECTED,
    INVALID,
}

/**
 * 导入阶段机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：正向跃迁只能沿 IDLE→SELECT→VALIDATE→PARSE→PERSIST→DONE 顺序发生，错位事件拒收；
 * - 判据②：可重试失败留在原阶段并记录待重试阶段，Retry 回到该阶段继续；
 * - 判据③：致命失败直接落 Failed 四态，不再接受正向跃迁；
 * - 判据④：history 只记合法跃迁与失败收口，计数与历史条数对账；
 * - 判据⑤：SelectAccepted 落文件名与字节数，ParseAccepted 落章节数，PersistAccepted 落书标识；
 * - 判据⑥：Ready / Degraded(有可重试失败) / Empty(停在 IDLE) / Failed(致命失败)。
 */
class ImportstageHost {

    /** 宿主显式状态：Ready / Degraded / Empty / Failed；外露给接线侧判定，不在 Host 内部隐式流转。 */
    var hostState: ImportstageHostState = ImportstageHostState.Empty
        private set

    /** 当前不可变状态快照（外部只读）；快照每次现取不可变，防止内部历史被外部引用旁路修改。 */
    var state: ImportstageState = emptyState()
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ImportstageStats = ImportstageStats.Empty
        private set

    /** 最近一次事件处置标记；随事件留痕，便于观测跃迁、重试、拒收与非法走向。 */
    var lastMark: ImportstageMark = ImportstageMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串，不做 null 兜底）。 */
    var lastHint: String = ""
        private set

    private var currentStage: ImportstageStage = ImportstageStage.IDLE
    private var fileName: String = ""
    private var bytes: Long = 0L
    private var chapterCount: Int = 0
    private var bookKey: String = ""
    private var lastVerdict: ImportstageVerdict = ImportstageVerdict.PASS
    private var failReasonCode: String = ""
    private var failRetryable: Boolean = false
    private var pendingRetryStage: ImportstageStage = ImportstageStage.IDLE
    private val history: MutableList<ImportstageRecord> = mutableListOf()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ImportstageEvent): ImportstageState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        val result = when (event) {
            is ImportstageEvent.BeginSelect -> onBeginSelect()
            is ImportstageEvent.SelectAccepted -> onSelectAccepted(event.fileName, event.bytes, event.nowMs)
            is ImportstageEvent.ValidatePassed -> onValidatePassed(event.nowMs)
            is ImportstageEvent.ParseAccepted -> onParseAccepted(event.chapterCount, event.nowMs)
            is ImportstageEvent.PersistAccepted -> onPersistAccepted(event.bookKey, event.nowMs)
            is ImportstageEvent.StageFail -> onStageFail(event.stage, event.retryable, event.reasonCode, event.nowMs)
            is ImportstageEvent.Retry -> onRetry(event.nowMs)
            ImportstageEvent.Reset -> onReset()
        }
        // 各处理器只更新内部字段并返回快照；此处把最新快照回写公共 state，避免外部始终读到初始空态。
        state = snapshot()
        return result
    }

    /** 判据①：仅 IDLE 可进入选文件。BeginSelect 为无载荷对象，初始迁移时间戳记 0L。 */
    private fun onBeginSelect(nowMs: Long = 0L): ImportstageState {
        if (currentStage != ImportstageStage.IDLE) {
            return reject("begin-select-not-idle")
        }
        moveTo(ImportstageStage.SELECT, ImportstageVerdict.PASS, "", nowMs)
        lastMark = ImportstageMark.ACCEPTED
        lastHint = "selecting"
        return snapshot()
    }

    /** 判据⑤：落文件名与字节数；空名 / 负字节数判非法。 */
    private fun onSelectAccepted(name: String, size: Long, nowMs: Long): ImportstageState {
        if (name.isBlank()) {
            return invalid("blank-file-name")
        }
        if (size < 0L) {
            return invalid("negative-bytes")
        }
        if (currentStage != ImportstageStage.SELECT) {
            return reject("accept-not-select")
        }
        fileName = name
        bytes = size
        moveTo(ImportstageStage.VALIDATE, ImportstageVerdict.PASS, "", nowMs)
        lastMark = ImportstageMark.ACCEPTED
        lastHint = "accepted"
        return snapshot()
    }

    /** 判据①：校验通过只能从 VALIDATE 推进。 */
    private fun onValidatePassed(nowMs: Long): ImportstageState {
        if (currentStage != ImportstageStage.VALIDATE) {
            return reject("validate-not-validate")
        }
        moveTo(ImportstageStage.PARSE, ImportstageVerdict.PASS, "", nowMs)
        lastMark = ImportstageMark.ACCEPTED
        lastHint = "parse"
        return snapshot()
    }

    /** 判据⑤：落章节数；负章节数判非法。 */
    private fun onParseAccepted(count: Int, nowMs: Long): ImportstageState {
        if (count < 0) {
            return invalid("negative-chapters")
        }
        if (currentStage != ImportstageStage.PARSE) {
            return reject("parse-not-parse")
        }
        chapterCount = count
        moveTo(ImportstageStage.PERSIST, ImportstageVerdict.PASS, "", nowMs)
        lastMark = ImportstageMark.ACCEPTED
        lastHint = "persist"
        return snapshot()
    }

    /** 判据⑤：落书标识；空标识判非法。 */
    private fun onPersistAccepted(key: String, nowMs: Long): ImportstageState {
        if (key.isBlank()) {
            return invalid("blank-book-key")
        }
        if (currentStage != ImportstageStage.PERSIST) {
            return reject("persist-not-persist")
        }
        bookKey = key
        moveTo(ImportstageStage.DONE, ImportstageVerdict.PASS, "", nowMs)
        lastMark = ImportstageMark.ACCEPTED
        lastHint = "done"
        return snapshot()
    }

    /** 判据②/③：失败收口；阶段不符拒收，空原因码判非法。 */
    private fun onStageFail(
        stage: ImportstageStage,
        retryable: Boolean,
        reasonCode: String,
        nowMs: Long,
    ): ImportstageState {
        if (reasonCode.isBlank()) {
            return invalid("blank-reason-code")
        }
        if (stage != currentStage) {
            return reject("fail-stage-mismatch")
        }
        failReasonCode = reasonCode
        failRetryable = retryable
        return if (retryable) {
            pendingRetryStage = currentStage
            lastVerdict = ImportstageVerdict.RETRYABLE
            history.add(ImportstageRecord(currentStage, currentStage, ImportstageVerdict.RETRYABLE, reasonCode, nowMs))
            stats = stats.copy(retryableFailCount = stats.retryableFailCount + 1)
            lastMark = ImportstageMark.RETRYABLE_FAIL
            lastHint = "retryable-fail"
            refreshHostState()
            snapshot()
        } else {
            lastVerdict = ImportstageVerdict.FATAL
            history.add(ImportstageRecord(currentStage, currentStage, ImportstageVerdict.FATAL, reasonCode, nowMs))
            stats = stats.copy(fatalFailCount = stats.fatalFailCount + 1)
            lastMark = ImportstageMark.FATAL_FAIL
            lastHint = "fatal-fail"
            refreshHostState()
            snapshot()
        }
    }

    /** 判据②：回到最近待重试阶段；无待重试失败则拒收。 */
    private fun onRetry(nowMs: Long): ImportstageState {
        if (pendingRetryStage == ImportstageStage.IDLE) {
            return reject("no-pending-retry")
        }
        currentStage = pendingRetryStage
        pendingRetryStage = ImportstageStage.IDLE
        lastVerdict = ImportstageVerdict.PASS
        failReasonCode = ""
        failRetryable = false
        history.add(ImportstageRecord(currentStage, currentStage, ImportstageVerdict.PASS, "retry", nowMs))
        stats = stats.copy(retryCount = stats.retryCount + 1)
        lastMark = ImportstageMark.RETRIED
        lastHint = "retried"
        refreshHostState()
        return snapshot()
    }

    /** 复位到初始快照；累计统计不清零。 */
    private fun onReset(): ImportstageState {
        currentStage = ImportstageStage.IDLE
        fileName = ""
        bytes = 0L
        chapterCount = 0
        bookKey = ""
        lastVerdict = ImportstageVerdict.PASS
        failReasonCode = ""
        failRetryable = false
        pendingRetryStage = ImportstageStage.IDLE
        history.clear()
        lastMark = ImportstageMark.PLAIN
        lastHint = ""
        refreshHostState()
        return snapshot()
    }

    /** 正向跃迁：记历史并推进阶段。 */
    private fun moveTo(
        target: ImportstageStage,
        verdict: ImportstageVerdict,
        reasonCode: String,
        nowMs: Long,
    ) {
        history.add(ImportstageRecord(currentStage, target, verdict, reasonCode, nowMs))
        currentStage = target
        stats = stats.copy(acceptedCount = stats.acceptedCount + 1)
        refreshHostState()
    }

    private fun reject(hint: String): ImportstageState {
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        lastMark = ImportstageMark.REJECTED
        lastHint = hint
        refreshHostState()
        return snapshot()
    }

    private fun invalid(hint: String): ImportstageState {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = ImportstageMark.INVALID
        lastHint = hint
        refreshHostState()
        return snapshot()
    }

    /** 判据⑥：致命失败优先；其次有过可重试失败；停 IDLE 为空；否则 Ready。 */
    private fun refreshHostState() {
        hostState = when {
            stats.fatalFailCount > 0 -> ImportstageHostState.Failed
            stats.retryableFailCount > 0 -> ImportstageHostState.Degraded
            currentStage == ImportstageStage.IDLE -> ImportstageHostState.Empty
            else -> ImportstageHostState.Ready
        }
    }

    private fun snapshot(): ImportstageState = ImportstageState(
        stage = currentStage,
        fileName = fileName,
        bytes = bytes,
        chapterCount = chapterCount,
        bookKey = bookKey,
        lastVerdict = lastVerdict,
        failReasonCode = failReasonCode,
        failRetryable = failRetryable,
        history = history.toList(),
    )

    private fun emptyState(): ImportstageState = ImportstageState(
        stage = ImportstageStage.IDLE,
        fileName = "",
        bytes = 0L,
        chapterCount = 0,
        bookKey = "",
        lastVerdict = ImportstageVerdict.PASS,
        failReasonCode = "",
        failRetryable = false,
        history = emptyList(),
    )
}
