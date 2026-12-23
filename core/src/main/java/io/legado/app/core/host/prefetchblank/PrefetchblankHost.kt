package io.legado.app.core.host.prefetchblank

/**
 * 预取空态宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 空态口径：
 * - 三种类型各配固定文案键：单章书 / 已到末章 / 内存不足；文案键稳定，
 *   视觉层按键取文案，本层不拼展示文案；
 * - 建议项优先用自定义列表：逐项去空白、剔空项；自定义整体为空才回退内置；
 * - 建议项数量夹到构造上限；上下文超长按非法处理，进 Failed 态，不兜底成普通空态。
 */
class PrefetchblankHost(maxSuggestions: Int = DEFAULT_MAX_SUGGESTIONS) {

    private val maxSuggestions: Int = maxSuggestions.coerceIn(MIN_SUGGESTIONS, MAX_SUGGESTIONS)

    private var initialized = false
    private var last: PfbState = PfbState(PfbKind.SingleChapter, "", emptyList(), "")
    /** 最近一次事件处置标记；对外只读，写入仍仅限宿主内部。 */
    var lastMark: PfbMark = PfbMark.OK
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PrefetchblankStats = PrefetchblankStats.Empty
        private set

    /** 投递一个空态事件，返回空态只读快照。 */
    fun accept(event: PfbEvent): PfbState = when (event) {
        is PfbEvent.Show -> show(event.kind, event.context, event.customSuggestions)
        PfbEvent.Reset -> onReset()
    }

    /** 按空态类型与上下文展示空态；可附带自定义建议列表。 */
    fun show(kind: PfbKind, context: String, customSuggestions: List<String>): PfbState {
        stats = stats.copy(shown = stats.shown + 1)
        if (context.length > MAX_CONTEXT_LENGTH) {
            stats = stats.copy(invalid = stats.invalid + 1)
            initialized = true
            lastMark = PfbMark.INVALID
            last = PfbState(
                kind = kind,
                copyKey = "prefetch.blank.invalid",
                suggestions = emptyList(),
                reason = "context too long",
            )
            return last
        }
        val builtIn = builtInSuggestions(kind)
        val cleanedCustom = customSuggestions.map { it.trim() }.filter { it.isNotEmpty() }
        val mark: PfbMark
        val suggestions: List<String>
        if (cleanedCustom.isNotEmpty()) {
            stats = stats.copy(custom = stats.custom + 1)
            mark = PfbMark.CUSTOM
            suggestions = cleanedCustom.take(maxSuggestions)
        } else {
            if (customSuggestions.isNotEmpty()) {
                stats = stats.copy(fallback = stats.fallback + 1)
            }
            mark = PfbMark.OK
            suggestions = builtIn.take(maxSuggestions)
        }
        initialized = true
        lastMark = mark
        last = PfbState(kind = kind, copyKey = copyKeyOf(kind), suggestions = suggestions, reason = "")
        return last
    }

    /** 当前空态只读快照。 */
    fun state(): PfbState = last

    /** 当前宿主显式状态。 */
    fun stage(): PfbStage = when {
        !initialized -> PfbStage.Empty
        lastMark == PfbMark.INVALID -> PfbStage.Failed
        lastMark == PfbMark.CUSTOM -> PfbStage.Degraded
        else -> PfbStage.Ready
    }

    private fun onReset(): PfbState {
        initialized = false
        lastMark = PfbMark.OK
        last = PfbState(PfbKind.SingleChapter, "", emptyList(), "")
        return last
    }

    private fun copyKeyOf(kind: PfbKind): String = when (kind) {
        PfbKind.SingleChapter -> "prefetch.blank.single_chapter"
        PfbKind.AtLastChapter -> "prefetch.blank.at_last"
        PfbKind.MemoryLow -> "prefetch.blank.memory_low"
    }

    private fun builtInSuggestions(kind: PfbKind): List<String> = when (kind) {
        PfbKind.SingleChapter -> listOf("从头通读本章", "查看目录")
        PfbKind.AtLastChapter -> listOf("返回上一章", "检查更新章节")
        PfbKind.MemoryLow -> listOf("清理后台应用", "关闭多余缓存")
    }

    private companion object {
        /** 上下文允许的最大字符数；超出按非法处理。 */
        const val MAX_CONTEXT_LENGTH: Int = 64
        const val MIN_SUGGESTIONS: Int = 1
        const val MAX_SUGGESTIONS: Int = 8
        const val DEFAULT_MAX_SUGGESTIONS: Int = 4
    }
}
