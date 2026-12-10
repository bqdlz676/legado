package io.legado.app.core.host.dictblank

/**
 * 取词空态宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 空态口径：
 * - 三种类型各配固定文案键：查无结果 / 离线无词典 / 词典未启用；文案键稳定，
 *   视觉层按键取文案，本层不拼展示文案。
 * - 建议项优先用自定义列表：逐项去空白、剔空项；自定义整体为空才回退内置。
 * - 建议项数量夹到构造上限；上下文超长按非法处理，进 Failed 态，不兜底成
 *   普通空态。
 */
class DictblankHost(maxSuggestions: Int = DEFAULT_MAX_SUGGESTIONS) {

    private val recorder = DictblankStatsRecorder()

    private val maxSuggestions: Int = maxSuggestions.coerceIn(MIN_SUGGESTIONS, MAX_SUGGESTIONS)

    private var initialized = false
    private var last: BlankState = BlankState(
        kind = BlankKind.NoResult,
        copyKey = "",
        suggestions = emptyList(),
        reason = "",
    )
    private var lastMark: BlankMark = BlankMark.OK

    /**
     * 投递一个空态事件，返回空态只读快照。
     * 为什么事件分流：Show 走展示规则、Reset 回到初始态；复位只清状态不清累计统计，历史上报不丢。
     */
    fun accept(event: BlankEvent): BlankState = when (event) {
        is BlankEvent.Show -> show(event.kind, event.context, event.customSuggestions)
        is BlankEvent.Reset -> onReset()
    }

    /**
     * 按空态类型与上下文展示空态；可附带自定义建议列表。
     * 为什么自定义优先：清理后非空才用自定义，整体为空回退内置；上下文超长判非法，不兜底成普通空态。
     */
    fun show(kind: BlankKind, context: String, customSuggestions: List<String>): BlankState {
        recorder.recordShown()
        if (context.length > MAX_CONTEXT_LENGTH) {
            recorder.recordInvalid()
            initialized = true
            lastMark = BlankMark.INVALID
            last = BlankState(
                kind = kind,
                copyKey = "dict.blank.invalid",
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
            if (customSuggestions.isNotEmpty()) recorder.recordFallback()
            mark = BlankMark.OK
            suggestions = builtIn.take(maxSuggestions)
        }
        initialized = true
        lastMark = mark
        last = BlankState(kind = kind, copyKey = copyKeyOf(kind), suggestions = suggestions, reason = "")
        return last
    }

    /** 当前空态只读快照；引用透出后内部状态不被外部改乱。 */
    fun state(): BlankState = last

    /** 当前宿主显式状态；视觉层按枚举分流，不必逐条判定标记做 when。 */
    fun stage(): BlankStage = when {
        !initialized -> BlankStage.Empty
        lastMark == BlankMark.INVALID -> BlankStage.Failed
        lastMark == BlankMark.CUSTOM -> BlankStage.Degraded
        else -> BlankStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): DictblankStats = recorder.snapshot()

    private fun onReset(): BlankState {
        initialized = false
        lastMark = BlankMark.OK
        last = BlankState(
            kind = BlankKind.NoResult,
            copyKey = "",
            suggestions = emptyList(),
            reason = "",
        )
        return last
    }

    private fun copyKeyOf(kind: BlankKind): String = when (kind) {
        BlankKind.NoResult -> "dict.blank.no_result"
        BlankKind.OfflineNoDict -> "dict.blank.offline_no_dict"
        BlankKind.Disabled -> "dict.blank.disabled"
    }

    private fun builtInSuggestions(kind: BlankKind): List<String> = when (kind) {
        BlankKind.NoResult -> listOf("换一个词试试", "清除当前选择")
        BlankKind.OfflineNoDict -> listOf("检查网络连接", "下载离线词典")
        BlankKind.Disabled -> listOf("去启用词典", "管理词典列表")
    }

    private companion object {
        /** 上下文允许的最大字符数；超出按非法处理。 */
        const val MAX_CONTEXT_LENGTH = 64
        const val MIN_SUGGESTIONS = 1
        const val MAX_SUGGESTIONS = 8
        const val DEFAULT_MAX_SUGGESTIONS = 4
    }
}
