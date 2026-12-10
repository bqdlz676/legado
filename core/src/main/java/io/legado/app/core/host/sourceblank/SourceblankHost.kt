package io.legado.app.core.host.sourceblank

/**
 * 书源空态判定宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 * 为什么这样做：空态归类与建议项收口在本类，壳层只交书源摘要与自定义建议、不就地改状态；
 * 纯 JVM 口径，不读系统钟、不依赖平台类型。
 *
 * 判定口径：
 * - 过滤后无条目 → NoSource；有条目但无一启用 → AllDisabled；
 *   有启用但无一健康 → AllFailed；否则 Normal。
 * - 建议项优先取自定义：逐项去空白、剔空项；自定义整体为空才回退内置；
 *   建议项数量夹到构造上限。
 * - Failed 为终端语义：除 DataMissing / Reset 外事件驳回不动。
 */
class SourceblankHost(maxSuggestions: Int = DEFAULT_MAX_SUGGESTIONS) {

    private val recorder = SourceblankStatsRecorder()

    private val maxSuggestions: Int = maxSuggestions.coerceIn(MIN_SUGGESTIONS, MAX_SUGGESTIONS)
    private var state: BlankHostState = BlankHostState.Empty(
        BlankSnapshot(BlankKind.NoSource, "", emptyList(), ""),
    )
    private var mark: BlankMark = BlankMark.OK

    /** 投递一个空态事件，返回判定回执。 */
    fun accept(event: BlankEvent): BlankResult {
        recorder.recordEvent()
        return when (event) {
            is BlankEvent.Evaluate -> onEvaluate(event.briefs, event.customSuggestions)
            is BlankEvent.DataMissing -> onDataMissing(event.reason)
            is BlankEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SourceblankStats = recorder.snapshot()

    private fun onEvaluate(briefs: List<SourceBrief>, customSuggestions: List<String>): BlankResult {
        failedGuard()?.let { return it }
        val valid = briefs.filter { it.id.isNotEmpty() }
        val invalid = briefs.size - valid.size
        if (invalid > 0) recorder.recordInvalid()
        val enabledCount = valid.count { it.enabled }
        val healthyCount = valid.count { it.enabled && it.healthy }
        val kind = when {
            valid.isEmpty() -> BlankKind.NoSource
            enabledCount == 0 -> {
                recorder.recordDegraded()
                BlankKind.AllDisabled
            }
            healthyCount == 0 -> BlankKind.AllFailed
            else -> BlankKind.Normal
        }
        val suggestions = resolveSuggestions(kind, customSuggestions)
        val snapshot = BlankSnapshot(kind, copyKeyOf(kind), suggestions, "")
        state = when (kind) {
            BlankKind.NoSource -> BlankHostState.Empty(snapshot)
            BlankKind.AllDisabled -> BlankHostState.Degraded(snapshot)
            BlankKind.AllFailed -> BlankHostState.Failed(snapshot)
            BlankKind.Normal -> BlankHostState.Ready(snapshot)
        }
        return result()
    }

    private fun onDataMissing(reason: String): BlankResult {
        state = BlankHostState.Failed(BlankSnapshot(BlankKind.AllFailed, "", emptyList(), reason))
        mark = BlankMark.INVALID
        return BlankResult(state, mark, reason)
    }

    private fun onReset(): BlankResult {
        state = BlankHostState.Empty(BlankSnapshot(BlankKind.NoSource, "", emptyList(), ""))
        mark = BlankMark.OK
        return BlankResult(state, mark, null)
    }

    private fun failedGuard(): BlankResult? {
        val cur = state
        if (cur !is BlankHostState.Failed) return null
        recorder.recordInvalid()
        // Failed 终端态：后续事件驳回回执固定拦截文案，不回带首次 DataMissing 的首因。
        return BlankResult(cur, BlankMark.INVALID, GUARD_REASON)
    }

    private fun resolveSuggestions(kind: BlankKind, custom: List<String>): List<String> {
        val cleaned = custom.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleaned.isNotEmpty()) {
            recorder.recordCustom()
            mark = BlankMark.CUSTOM
            return cleaned.take(maxSuggestions)
        }
        if (custom.isNotEmpty()) {
            recorder.recordFallback()
            mark = BlankMark.FALLBACK
        } else {
            mark = BlankMark.OK
        }
        return builtInSuggestions(kind).take(maxSuggestions)
    }

    private fun copyKeyOf(kind: BlankKind): String = when (kind) {
        BlankKind.NoSource -> "source.blank.no_source"
        BlankKind.AllDisabled -> "source.blank.all_disabled"
        BlankKind.AllFailed -> "source.blank.all_failed"
        BlankKind.Normal -> ""
    }

    private fun builtInSuggestions(kind: BlankKind): List<String> = when (kind) {
        BlankKind.NoSource -> listOf("导入本地书源", "从网络订阅书源")
        BlankKind.AllDisabled -> listOf("在列表中启用书源", "检查书源开关")
        BlankKind.AllFailed -> listOf("更新失效书源", "切换备用书源")
        BlankKind.Normal -> emptyList()
    }

    private fun result(): BlankResult = BlankResult(state, mark, null)

    private companion object {

        const val MIN_SUGGESTIONS = 1
        const val MAX_SUGGESTIONS = 8
        const val DEFAULT_MAX_SUGGESTIONS = 4

        /** Failed 态后续事件的固定拦截文案。 */
        const val GUARD_REASON = "数据缺失态，事件被驳回"
    }
}

/**
 * 空态回执。
 *
 * @property state 判定后的显式四态
 * @property mark 判定标记
 * @property reason 拦截原因；正常通过为 null
 */
data class BlankResult(
    val state: BlankHostState,
    val mark: BlankMark,
    val reason: String?,
)
