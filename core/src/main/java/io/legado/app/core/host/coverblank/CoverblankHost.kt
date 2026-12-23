package io.legado.app.core.host.coverblank

/**
 * 封面空态宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 空态口径：
 * - 三种类型各配固定文案键与重试建议键：加载中 / 已损坏 / 纯文本无封面；
 *   文案键稳定，视觉层按键取文案，本层不拼展示文案。
 * - 建议项优先用自定义列表：逐项去空白、剔空项；自定义整体为空才回退内置。
 * - 建议项数量夹到构造上限；上下文超长按非法处理，进 Failed 态，不兜底成
 *   普通空态。
 */
class CoverblankHost(maxSuggestions: Int = DEFAULT_MAX_SUGGESTIONS) {

    private val recorder = CoverblankStatsRecorder()

    private val maxSuggestions: Int = maxSuggestions.coerceIn(MIN_SUGGESTIONS, MAX_SUGGESTIONS)

    private var initialized = false
    private var last: BlankState = BlankState(
        kind = BlankKind.Loading,
        copyKey = "",
        retryKey = "",
        suggestions = emptyList(),
        reason = "",
    )
    private var lastMark: CoverblankMark = CoverblankMark.OK

    /** 投递一个空态事件，返回空态只读快照。 */
    fun accept(event: CoverblankEvent): BlankState = when (event) {
        is CoverblankEvent.Show -> show(event.kind, event.context, event.customSuggestions)
        is CoverblankEvent.Reset -> onReset()
    }

    /** 按空态类型与上下文展示空态；可附带自定义建议列表。 */
    fun show(kind: BlankKind, context: String, customSuggestions: List<String>): BlankState {
        recorder.recordShown(kind)
        if (context.length > MAX_CONTEXT_LENGTH) {
            recorder.recordInvalid()
            initialized = true
            lastMark = CoverblankMark.INVALID
            last = BlankState(
                kind = kind,
                copyKey = "cover.blank.invalid",
                retryKey = "cover.retry.none",
                suggestions = emptyList(),
                reason = "context too long",
            )
            return last
        }
        val builtIn = builtInSuggestions(kind)
        val cleanedCustom = customSuggestions.map { it.trim() }.filter { it.isNotEmpty() }
        val mark: CoverblankMark
        val suggestions: List<String>
        if (cleanedCustom.isNotEmpty()) {
            recorder.recordCustom()
            mark = CoverblankMark.CUSTOM
            suggestions = cleanedCustom.take(maxSuggestions)
        } else {
            if (customSuggestions.isNotEmpty()) recorder.recordFallback()
            mark = CoverblankMark.OK
            suggestions = builtIn.take(maxSuggestions)
        }
        initialized = true
        lastMark = mark
        last = BlankState(
            kind = kind,
            copyKey = copyKeyOf(kind),
            retryKey = retryKeyOf(kind),
            suggestions = suggestions,
            reason = "",
        )
        return last
    }

    /** 当前空态只读快照。 */
    fun state(): BlankState = last

    /** 当前宿主显式状态。 */
    fun stage(): CoverblankStage = when {
        !initialized -> CoverblankStage.Empty
        lastMark == CoverblankMark.INVALID -> CoverblankStage.Failed
        lastMark == CoverblankMark.CUSTOM -> CoverblankStage.Degraded
        else -> CoverblankStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): CoverblankStats = recorder.snapshot()

    private fun onReset(): BlankState {
        initialized = false
        lastMark = CoverblankMark.OK
        last = BlankState(
            kind = BlankKind.Loading,
            copyKey = "",
            retryKey = "",
            suggestions = emptyList(),
            reason = "",
        )
        return last
    }

    private fun copyKeyOf(kind: BlankKind): String = when (kind) {
        BlankKind.Loading -> "cover.blank.loading"
        BlankKind.Corrupted -> "cover.blank.corrupted"
        BlankKind.PlainText -> "cover.blank.plain_text"
    }

    private fun retryKeyOf(kind: BlankKind): String = when (kind) {
        BlankKind.Loading -> "cover.retry.reload"
        BlankKind.Corrupted -> "cover.retry.reopen"
        BlankKind.PlainText -> "cover.retry.none"
    }

    private fun builtInSuggestions(kind: BlankKind): List<String> = when (kind) {
        BlankKind.Loading -> listOf("等待封面加载", "稍后重试")
        BlankKind.Corrupted -> listOf("重新加载封面", "更换书籍来源")
        BlankKind.PlainText -> listOf("继续阅读正文", "查看书籍简介")
    }

    private companion object {
        /** 上下文允许的最大字符数；超出按非法处理。 */
        const val MAX_CONTEXT_LENGTH = 64
        const val MIN_SUGGESTIONS = 1
        const val MAX_SUGGESTIONS = 8
        const val DEFAULT_MAX_SUGGESTIONS = 4
    }
}
