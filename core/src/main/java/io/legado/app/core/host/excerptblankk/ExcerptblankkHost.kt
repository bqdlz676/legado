package io.legado.app.core.host.excerptblankk

/**
 * 摘录空态装配宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 判定口径：
 * - 摘录长度为零：装配 EmptyExcerpt 文案，进 Empty 态。
 * - 摘录非空但全为空白：装配 BlankOnly 文案，进 Empty 态。
 * - 摘录超长且不含有效句（无汉字、句尾无收束标点）：装配 OversizedNoSentence
 *   文案，进 Degraded 态，允许重试。
 * - 长度上限非正整数：参数非法，进 Failed 态。
 * - 其余有效摘录：放行进 Ready 态，文案键留空，不兜底成空态提示。
 */
class ExcerptblankkHost {

    private val recorder = ExcerptblankkStatsRecorder()

    private var initialized = false
    private var current: BlankStage = BlankStage.Empty
    private var last: BlankState = BlankState("", "", "", false, 0L)

    /**
     * 事件入口：壳层只把摘录文本与上限翻译成封闭事件，判定与文案收口在本宿主。
     * 先分派到上报或复位分支，便于把非法与复位事件一并纳入观测打点。
     */
    fun accept(event: BlankEvent): BlankState = when (event) {
        is BlankEvent.Report -> report(event.excerpt, event.maxLen, event.nowMs)
        BlankEvent.Reset -> onReset()
    }

    /** 上报一段摘录，按三种空态场景判定并装配文案。 */
    fun report(excerpt: String, maxLen: Int, nowMs: Long): BlankState {
        recorder.recordEvent()
        if (maxLen < 1) {
            current = BlankStage.Failed
            initialized = true
            last = BlankState("", "", "", false, nowMs)
            return last
        }
        if (excerpt.isEmpty()) {
            recorder.recordEmpty()
            return assemble(BlankCause.EmptyExcerpt, nowMs)
        }
        if (excerpt.isBlank()) {
            recorder.recordEmpty()
            return assemble(BlankCause.BlankOnly, nowMs)
        }
        if (excerpt.length > maxLen && !hasValidSentence(excerpt)) {
            recorder.recordOversized()
            recorder.recordDegraded()
            return assemble(BlankCause.OversizedNoSentence, nowMs)
        }
        recorder.recordReady()
        current = BlankStage.Ready
        initialized = true
        last = BlankState("", "", "", false, nowMs)
        return last
    }

    private fun hasValidSentence(text: String): Boolean {
        for (ch in text) {
            if (ch in '\u4e00'..'\u9fff') {
                return true
            }
        }
        val tail = text[text.length - 1]
        return tail == '。' || tail == '！' || tail == '？' || tail == '!' || tail == '?' || tail == '…'
    }

    private fun assemble(cause: BlankCause, nowMs: Long): BlankState {
        val code: String
        val copyKey: String
        val fixKey: String
        val retryable: Boolean
        when (cause) {
            BlankCause.EmptyExcerpt -> {
                code = "empty_excerpt"
                copyKey = "excerpt.blank.empty_excerpt"
                fixKey = "excerpt.blank.fix.write"
                retryable = false
                current = BlankStage.Empty
            }
            BlankCause.BlankOnly -> {
                code = "blank_only"
                copyKey = "excerpt.blank.blank_only"
                fixKey = "excerpt.blank.fix.trim"
                retryable = false
                current = BlankStage.Empty
            }
            BlankCause.OversizedNoSentence -> {
                code = "oversized_no_sentence"
                copyKey = "excerpt.blank.oversized"
                fixKey = "excerpt.blank.fix.shorten"
                retryable = true
                current = BlankStage.Degraded
            }
        }
        initialized = true
        last = BlankState(code, copyKey, fixKey, retryable, nowMs)
        return last
    }

    /** 当前装配只读结果。 */
    fun state(): BlankState = last

    /** 当前宿主显式状态。 */
    fun stage(): BlankStage = if (!initialized) BlankStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): ExcerptblankkStats = recorder.snapshot()

    private fun onReset(): BlankState {
        initialized = false
        current = BlankStage.Empty
        last = BlankState("", "", "", false, 0L)
        return last
    }
}
