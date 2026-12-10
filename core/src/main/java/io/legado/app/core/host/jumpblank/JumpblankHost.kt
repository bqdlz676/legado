package io.legado.app.core.host.jumpblank

/**
 * 跳转空态宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 空态口径：
 * - 三种类型各配固定文案键：无进度 / 新书首章 / 进度失效；文案键稳定，
 *   视觉层按键取文案，本层不拼展示文案。
 * - 建议项优先用自定义列表：逐项去空白、剔空项；自定义整体为空才回退内置。
 * - 建议项数量夹到构造上限；上下文超长按非法处理，进 Failed 态，不兜底成
 *   普通空态。
 */
class JumpblankHost(maxSuggestions: Int = DEFAULT_MAX_SUGGESTIONS) {

    private val recorder = JumpblankStatsRecorder()

    private val maxSuggestions: Int = maxSuggestions.coerceIn(MIN_SUGGESTIONS, MAX_SUGGESTIONS)

    private var initialized = false
    private var last: BlankState = BlankState(BlankKind.NoProgress, "", emptyList(), "")
    private var lastMark: BlankMark = BlankMark.OK

    /**
     * 投递一个空态事件，返回空态只读快照。
     * 为什么事件收口在这一个入口：上下文长度校验、建议项去空截断与内置/自定义取舍
     * 只此一处改内部空态，外部不就地改建议列表，保证 Ready/Degraded/Empty/Failed 四态口径一致。
     */
    fun accept(event: BlankEvent): BlankState = when (event) {
        is BlankEvent.Show -> show(event.kind, event.context, event.customSuggestions)
        is BlankEvent.Reset -> onReset()
    }

    /** 按空态类型与上下文展示空态；可附带自定义建议列表。 */
    fun show(kind: BlankKind, context: String, customSuggestions: List<String>): BlankState {
        recorder.recordShown()
        if (context.length > MAX_CONTEXT_LENGTH) {
            recorder.recordInvalid()
            initialized = true
            lastMark = BlankMark.INVALID
            last = BlankState(
                kind = kind,
                copyKey = "jump.blank.invalid",
                suggestions = emptyList(),
                reason = "context too long",
            )
            return last
        }
        val builtIn = builtInSuggestions(kind)
        val cleanedCustom = customSuggestions.map { it.trim() }.filter { it.isNotEmpty() }
        val mark: BlankMark
        val suggestions: List<String>
        if (cleanedCustom.isNotEmpty()) {
            recorder.recordCustom()
            mark = BlankMark.CUSTOM
            suggestions = cleanedCustom.take(maxSuggestions)
        } else {
            if (customSuggestions.isNotEmpty()) {
                recorder.recordFallback()
            }
            mark = BlankMark.OK
            suggestions = builtIn.take(maxSuggestions)
        }
        initialized = true
        lastMark = mark
        last = BlankState(kind = kind, copyKey = copyKeyOf(kind), suggestions = suggestions, reason = "")
        return last
    }

    /** 当前空态只读快照。 */
    fun state(): BlankState = last

    /** 当前宿主显式状态。 */
    fun stage(): BlankStage = when {
        !initialized -> BlankStage.Empty
        lastMark == BlankMark.INVALID -> BlankStage.Failed
        lastMark == BlankMark.CUSTOM -> BlankStage.Degraded
        else -> BlankStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): JumpblankStats = recorder.snapshot()

    private fun onReset(): BlankState {
        initialized = false
        lastMark = BlankMark.OK
        last = BlankState(BlankKind.NoProgress, "", emptyList(), "")
        return last
    }

    private fun copyKeyOf(kind: BlankKind): String = when (kind) {
        BlankKind.NoProgress -> "jump.blank.no_progress"
        BlankKind.NewBook -> "jump.blank.new_book"
        BlankKind.ProgressInvalid -> "jump.blank.progress_invalid"
    }

    private fun builtInSuggestions(kind: BlankKind): List<String> = when (kind) {
        BlankKind.NoProgress -> listOf("继续上次阅读", "从第一章开始")
        BlankKind.NewBook -> listOf("开始阅读", "查看目录")
        BlankKind.ProgressInvalid -> listOf("重新定位章节", "清除失效进度")
    }

    private companion object {
        /** 上下文允许的最大字符数；超出按非法处理。 */
        const val MAX_CONTEXT_LENGTH: Int = 64
        const val MIN_SUGGESTIONS: Int = 1
        const val MAX_SUGGESTIONS: Int = 8
        const val DEFAULT_MAX_SUGGESTIONS: Int = 4
    }
}
