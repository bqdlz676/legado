package io.legado.app.core.host.clipblank

/**
 * 摘录空态宿主（纯 JVM，无 IO、无系统时钟、无协程、无正则、无随机）。
 *
 * 判定口径（按顺序命中即返回）：
 * - 选区非法（负偏移、起终颠倒、越过正文长度）：进 Failed 态，给选区修复建议。
 * - 正文为空：进 Empty 态，给翻章建议。
 * - 字数上限为 0 或负数：进 Degraded 态，给调整上限建议。
 * - 以上均未命中：进 Ready 态，给出可开始摘录的正常文案。
 */
class ClipblankHost {

    private val recorder = ClipblankStatsRecorder()

    private var initialized = false
    private var current: BlankStage = BlankStage.Empty
    private var last: BlankOut = blankState(0L)

    /** 投递一个空态探测事件，返回文案结果。 */
    fun accept(event: BlankEvent): BlankOut = when (event) {
        is BlankEvent.Probe -> probe(
            body = event.body,
            selectionStart = event.selectionStart,
            selectionEnd = event.selectionEnd,
            bodyLength = event.bodyLength,
            limit = event.limit,
            nowMs = event.nowMs,
        )

        BlankEvent.Reset -> onReset()
    }

    /** 上报正文、选区与上限，返回命中的空态文案。 */
    fun probe(
        body: String,
        selectionStart: Int,
        selectionEnd: Int,
        bodyLength: Int,
        limit: Int,
        nowMs: Long,
    ): BlankOut {
        recorder.recordEvent()
        val selectionIllegal = selectionStart < 0 ||
            selectionEnd < 0 ||
            selectionStart > selectionEnd ||
            selectionEnd > bodyLength
        if (selectionIllegal) {
            recorder.recordFailed()
            recorder.recordSelectionIllegal()
            current = BlankStage.Failed
            initialized = true
            last = BlankOut(KEY_SELECTION, MSG_SELECTION, SUG_SELECTION, REASON_SELECTION, nowMs)
            return last
        }
        if (isBlank(body) || bodyLength == 0) {
            recorder.recordEmpty()
            recorder.recordBodyBlank()
            current = BlankStage.Empty
            initialized = true
            last = BlankOut(KEY_BODY, MSG_BODY, SUG_BODY, REASON_BODY, nowMs)
            return last
        }
        if (limit <= 0) {
            recorder.recordDegraded()
            recorder.recordLimitZero()
            current = BlankStage.Degraded
            initialized = true
            last = BlankOut(KEY_LIMIT, MSG_LIMIT, SUG_LIMIT, REASON_LIMIT, nowMs)
            return last
        }
        recorder.recordReady()
        current = BlankStage.Ready
        initialized = true
        last = BlankOut(KEY_READY, MSG_READY, SUG_READY, REASON_OK, nowMs)
        return last
    }

    /** 当前文案只读结果。 */
    fun state(): BlankOut = last

    /** 当前宿主显式状态。 */
    fun stage(): BlankStage = if (!initialized) BlankStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): ClipblankStats = recorder.snapshot()

    private fun onReset(): BlankOut {
        initialized = false
        current = BlankStage.Empty
        last = blankState(0L)
        return last
    }

    private fun blankState(nowMs: Long): BlankOut =
        BlankOut("", "", "", REASON_OK, nowMs)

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

    private companion object {
        const val KEY_BODY = "clip.blank.body"
        const val KEY_SELECTION = "clip.blank.selection"
        const val KEY_LIMIT = "clip.blank.limit"
        const val KEY_READY = "clip.ready"

        const val MSG_BODY = "当前没有可复制的正文。"
        const val MSG_SELECTION = "选区无效，请重新选择要复制的文字。"
        const val MSG_LIMIT = "复制上限为 0，已按空态处理。"
        const val MSG_READY = "可以开始摘录复制。"

        const val SUG_BODY = "翻到有正文的章节后再执行摘录。"
        const val SUG_SELECTION = "拖动起止手柄，使选区落在正文范围内。"
        const val SUG_LIMIT = "在摘录设置中把字数上限调到大于 0。"
        const val SUG_READY = "选中文字后选择引用格式即可复制。"

        const val REASON_BODY = "body"
        const val REASON_SELECTION = "selection"
        const val REASON_LIMIT = "limit"
        const val REASON_OK = "ok"
    }
}
