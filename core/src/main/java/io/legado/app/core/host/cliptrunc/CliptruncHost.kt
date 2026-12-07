package io.legado.app.core.host.cliptrunc

/**
 * 摘录截断宿主（纯 JVM，无 IO、无系统时钟、无协程、无正则、无随机）。
 *
 * 截断口径：
 * - 上限字数为非正数：进 Failed 态；正文为空：进 Empty 态。
 * - 正文不超上限：整段保留，不补省略号。
 * - 超出上限时在限额内从后往前找停点：优先句末（。！？；），其次逗号（，、）；
 *   都找不到则在限额处硬切，进 Degraded 态。
 * - 发生截断时尾部补规范省略号「……」；保留长只数正文，不含省略号。
 */
class CliptruncHost {

    private val recorder = CliptruncStatsRecorder()

    private var initialized = false
    private var current: TruncStage = TruncStage.Empty
    private var last: TruncOut = blankState(0L)

    /** 投递一个截断事件，返回截断结果。 */
    fun accept(event: TruncEvent): TruncOut = when (event) {
        is TruncEvent.Report -> truncate(event.body, event.limit, event.nowMs)
        TruncEvent.Reset -> onReset()
    }

    /** 上报一段正文与字数上限，返回截断结果。 */
    fun truncate(body: String, limit: Int, nowMs: Long): TruncOut {
        recorder.recordEvent()
        if (limit <= 0) {
            recorder.recordFailed()
            current = TruncStage.Failed
            initialized = true
            last = blankState(nowMs)
            return last
        }
        if (isBlank(body)) {
            recorder.recordEmpty()
            current = TruncStage.Empty
            initialized = true
            last = blankState(nowMs)
            return last
        }
        val total = body.length
        if (total <= limit) {
            recorder.recordReady()
            current = TruncStage.Ready
            initialized = true
            last = TruncOut(
                text = body,
                originalLength = total,
                retainedLength = total,
                ellipsisAdded = false,
                cutAt = total,
                boundary = "无",
                nowMs = nowMs,
            )
            return last
        }
        var sentenceAt = -1
        var commaAt = -1
        val scanEnd = limit
        var index = 0
        while (index < scanEnd) {
            val c = body[index]
            if (isSentenceEnd(c)) {
                sentenceAt = index
            } else if (isComma(c)) {
                commaAt = index
            }
            index++
        }
        var keepEnd: Int
        var boundary: String
        if (sentenceAt >= 0) {
            keepEnd = sentenceAt + 1
            boundary = "句末"
            recorder.recordSentenceCut()
            recorder.recordReady()
            current = TruncStage.Ready
        } else if (commaAt >= 0) {
            keepEnd = commaAt + 1
            boundary = "逗号"
            recorder.recordCommaCut()
            recorder.recordReady()
            current = TruncStage.Ready
        } else {
            keepEnd = limit
            boundary = "硬切"
            recorder.recordHardCut()
            recorder.recordDegraded()
            current = TruncStage.Degraded
        }
        val kept = body.substring(0, keepEnd)
        recorder.recordEllipsis()
        initialized = true
        last = TruncOut(
            text = kept + ELLIPSIS,
            originalLength = total,
            retainedLength = kept.length,
            ellipsisAdded = true,
            cutAt = keepEnd,
            boundary = boundary,
            nowMs = nowMs,
        )
        return last
    }

    /** 当前截断只读结果。 */
    fun state(): TruncOut = last

    /** 当前宿主显式状态。 */
    fun stage(): TruncStage = if (!initialized) TruncStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): CliptruncStats = recorder.snapshot()

    private fun onReset(): TruncOut {
        initialized = false
        current = TruncStage.Empty
        last = blankState(0L)
        return last
    }

    private fun blankState(nowMs: Long): TruncOut =
        TruncOut("", 0, 0, false, 0, "无", nowMs)

    private fun isBlank(raw: String): Boolean {
        for (c in raw) {
            if (!isSpaceChar(c)) {
                return false
            }
        }
        return true
    }

    private fun isSpaceChar(c: Char): Boolean =
        c == ' ' || c == '\t' || c == '\n' || c == '\r'

    private fun isSentenceEnd(c: Char): Boolean =
        c == '。' || c == '！' || c == '？' || c == '；'

    private fun isComma(c: Char): Boolean =
        c == '，' || c == '、'

    private companion object {
        const val ELLIPSIS = "……"
    }
}
