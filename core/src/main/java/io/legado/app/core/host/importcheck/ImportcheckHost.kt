package io.legado.app.core.host.importcheck

/** 最近一次事件的处置标记；与公开只读属性同可见性，避免私有类型外泄。 */
enum class ImportcheckMark {
    PLAIN,
    ACCEPTED,
    WARN,
    FAIL,

    /** 预留，尚未接线：非法入参当前只置 FAIL 并记 invalidCount，未置本标记。 */
    INVALID,

    /** 预留，尚未接线：当前主源与测试均未置本标记。 */
    REJECTED,
}

/**
 * 文件校验迁移器（纯 JVM，可单测）。
 *
 * 校验顺序（短路在前）：非法入参 → 空文件 → 超大 → 扩展名 → 首字节编码。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：扩展名白名单 txt/epub/umd/md/zip/docx，名单外按首字节分流为提示或不通过；
 * - 判据②：字节数为 0 判 EMPTY_FILE，不可重试；
 * - 判据③：字节数超过 [MAX_BYTES] 判 TOO_LARGE，不可重试；
 * - 判据④：首字节落入控制字符区间判 SUSPECT_ENCODING，可重试；
 * - 判据⑤：每条结论带原因键、可重试标记与建议动作；
 * - 判据⑥：Ready / Degraded(提示通过或曾失败) / Empty(未校验) / Failed(最近不可重试不通过)。
 */
class ImportcheckHost {

    /** 宿主显式状态：Ready / Degraded / Empty / Failed；外露给接线侧判定，不在 Host 内部隐式流转。 */
    var hostState: ImportcheckHostState = ImportcheckHostState.Empty
        private set

    /** 当前不可变状态快照（外部只读）；快照每次现取不可变，防止内部历史被外部引用旁路修改。 */
    var state: ImportcheckState = emptyState()
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ImportcheckStats = ImportcheckStats.Empty
        private set

    /** 最近一次事件处置标记；随事件留痕，便于观测校验结论走向。 */
    var lastMark: ImportcheckMark = ImportcheckMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串，不做 null 兜底）。 */
    var lastHint: String = ""
        private set

    private val history: MutableList<ImportcheckResult> = mutableListOf()

    /** 单文件容量上限：200 MiB；超过判超大，避免整包灌入内存。 */

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ImportcheckEvent): ImportcheckState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ImportcheckEvent.Check -> onCheck(event.fileName, event.byteCount, event.firstByte, event.nowMs)
            ImportcheckEvent.Reset -> onReset()
        }
    }

    private fun onCheck(name: String, size: Long, first: Int, nowMs: Long): ImportcheckState {
        val result = judge(name, size, first, nowMs)
        history.add(result)
        when (result.verdict) {
            ImportcheckVerdict.PASS -> stats = stats.copy(passCount = stats.passCount + 1)
            ImportcheckVerdict.WARN -> stats = stats.copy(warnCount = stats.warnCount + 1)
            ImportcheckVerdict.FAIL -> {
                stats = stats.copy(failCount = stats.failCount + 1)
                if (result.retryable) {
                    stats = stats.copy(retryableFailCount = stats.retryableFailCount + 1)
                }
            }
        }
        if (result.reason == ImportcheckReason.INVALID_INPUT) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
        }
        lastMark = when (result.verdict) {
            ImportcheckVerdict.PASS -> ImportcheckMark.ACCEPTED
            ImportcheckVerdict.WARN -> ImportcheckMark.WARN
            ImportcheckVerdict.FAIL -> ImportcheckMark.FAIL
        }
        lastHint = result.reasonKey
        refreshHostState()
        return snapshot()
    }

    /** 纯函数校验：给定入参产出结论，不读外部状态。 */
    private fun judge(name: String, size: Long, first: Int, nowMs: Long): ImportcheckResult {
        if (size < 0L) {
            return fail(name, size, first, nowMs, ImportcheckReason.INVALID_INPUT, "check.input.negative-bytes", false, "retry-check")
        }
        if (first < BYTE_UNSET || first > BYTE_MAX) {
            return fail(name, size, first, nowMs, ImportcheckReason.INVALID_INPUT, "check.input.byte-range", false, "retry-check")
        }
        if (size == 0L) {
            return fail(name, size, first, nowMs, ImportcheckReason.EMPTY_FILE, "check.empty", false, "reselect-file")
        }
        if (size > MAX_BYTES) {
            return fail(name, size, first, nowMs, ImportcheckReason.TOO_LARGE, "check.too-large", false, "compress-or-split")
        }
        val ext = extensionOf(name)
        val allowed = ext in ALLOWED_EXTENSIONS
        if (!allowed) {
            if (looksText(first)) {
                return warn(name, size, first, nowMs, ImportcheckReason.EXT_UNKNOWN, "check.ext.unknown-soft", "confirm-open")
            }
            return fail(name, size, first, nowMs, ImportcheckReason.EXT_UNKNOWN, "check.ext.unknown", false, "reselect-file")
        }
        if (isSuspectByte(first)) {
            return fail(name, size, first, nowMs, ImportcheckReason.SUSPECT_ENCODING, "check.encoding", true, "retry-convert")
        }
        return pass(name, size, first, nowMs)
    }

    private fun extensionOf(name: String): String {
        val dot = name.lastIndexOf('.')
        if (dot < 0 || dot == name.length - 1) {
            return ""
        }
        return name.substring(dot + 1).lowercase()
    }

    /** 首字节像可读文本：可打印 ASCII 或常见多字节语种引导字节。 */
    private fun looksText(first: Int): Boolean {
        if (first == BYTE_UNSET) {
            return false
        }
        return (first in 0x20..0x7E) || (first in 0x81..0xFE)
    }

    /** 首字节落入控制字符区间，疑似编码损坏。 */
    private fun isSuspectByte(first: Int): Boolean {
        if (first == BYTE_UNSET) {
            return false
        }
        if (first == 0xEF || first == 0xFF || first == 0xFE) {
            return false
        }
        return first <= 0x08 || first == 0x0B || first == 0x0C || first in 0x0E..0x1F
    }

    private fun pass(name: String, size: Long, first: Int, nowMs: Long): ImportcheckResult =
        ImportcheckResult(
            verdict = ImportcheckVerdict.PASS,
            reason = ImportcheckReason.OK,
            reasonKey = "check.pass",
            retryable = false,
            action = "none",
            fileName = name,
            byteCount = size,
            firstByte = first,
            checkedAtMs = nowMs,
        )

    private fun warn(
        name: String,
        size: Long,
        first: Int,
        nowMs: Long,
        reason: ImportcheckReason,
        reasonKey: String,
        action: String,
    ): ImportcheckResult = ImportcheckResult(
        verdict = ImportcheckVerdict.WARN,
        reason = reason,
        reasonKey = reasonKey,
        retryable = false,
        action = action,
        fileName = name,
        byteCount = size,
        firstByte = first,
        checkedAtMs = nowMs,
    )

    private fun fail(
        name: String,
        size: Long,
        first: Int,
        nowMs: Long,
        reason: ImportcheckReason,
        reasonKey: String,
        retryable: Boolean,
        action: String,
    ): ImportcheckResult = ImportcheckResult(
        verdict = ImportcheckVerdict.FAIL,
        reason = reason,
        reasonKey = reasonKey,
        retryable = retryable,
        action = action,
        fileName = name,
        byteCount = size,
        firstByte = first,
        checkedAtMs = nowMs,
    )

    private fun onReset(): ImportcheckState {
        history.clear()
        lastMark = ImportcheckMark.PLAIN
        lastHint = ""
        refreshHostState()
        return snapshot()
    }

    /** 判据⑥：无记录为空；最近不可重试失败为 Failed；其余失败 / 提示为 Degraded。 */
    private fun refreshHostState() {
        if (history.isEmpty()) {
            hostState = ImportcheckHostState.Empty
            return
        }
        val latest = history.last()
        hostState = when {
            latest.verdict == ImportcheckVerdict.FAIL && !latest.retryable -> ImportcheckHostState.Failed
            latest.verdict == ImportcheckVerdict.FAIL -> ImportcheckHostState.Degraded
            latest.verdict == ImportcheckVerdict.WARN -> ImportcheckHostState.Degraded
            stats.failCount > 0 -> ImportcheckHostState.Degraded
            else -> ImportcheckHostState.Ready
        }
    }

    private fun snapshot(): ImportcheckState {
        state = ImportcheckState(
            latest = history.lastOrNull() ?: placeholderResult(),
            history = history.toList(),
        )
        return state
    }

    private fun placeholderResult(): ImportcheckResult = ImportcheckResult(
        verdict = ImportcheckVerdict.PASS,
        reason = ImportcheckReason.OK,
        reasonKey = "",
        retryable = false,
        action = "none",
        fileName = "",
        byteCount = 0L,
        firstByte = BYTE_UNSET,
        checkedAtMs = 0L,
    )

    private fun emptyState(): ImportcheckState = ImportcheckState(
        latest = placeholderResult(),
        history = emptyList(),
    )

    companion object {
        val ALLOWED_EXTENSIONS: Set<String> = setOf("txt", "epub", "umd", "md", "zip", "docx")

        /** 单文件容量上限：200 MiB；超过判超大，避免整包灌入内存。 */
        const val MAX_BYTES: Long = 209_715_200L

        /** 首字节未设哨兵：无首字节时置此值，不参与区间判定。 */
        const val BYTE_UNSET: Int = -1

        /** 单字节取值上界：首字节超出 [BYTE_UNSET, BYTE_MAX] 判非法。 */
        const val BYTE_MAX: Int = 255
    }
}
