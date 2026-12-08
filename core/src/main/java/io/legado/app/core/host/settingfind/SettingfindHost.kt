package io.legado.app.core.host.settingfind

import io.legado.app.core.host.settingfind.FindEvent
import io.legado.app.core.host.settingfind.FindField
import io.legado.app.core.host.settingfind.FindMark
import io.legado.app.core.host.settingfind.FindStage
import io.legado.app.core.host.settingfind.FindState
import io.legado.app.core.host.settingfind.HighlightSpan
import io.legado.app.core.host.settingfind.MatchedEntry
import io.legado.app.core.host.settingfind.SettingEntry
import io.legado.app.core.host.settingfind.SettingfindStats
import io.legado.app.core.host.settingfind.SettingfindStatsRecorder

/**
 * 搜索态显式四态：Ready / Degraded / Empty / Failed。
 *
 * 为什么不用 null 或空列表代替状态：无关键词、有结果但含非前缀兜底、数据缺失
 * 是三种交互分流（占位提示 vs 正常上屏 + 弱兜底 vs 错误回填），视觉层必须按态区分。
 */
sealed interface FindHostState {

    /** 结果齐备，上屏条目全部标题前缀命中。 */
    data class Ready(
        val snapshot: FindState,
    ) : FindHostState

    /** 存在非标题前缀条目；[tailFields] 给出兜底条目的档位序列。 */
    data class Degraded(
        val snapshot: FindState,
        val tailFields: List<FindField>,
    ) : FindHostState

    /** 尚未输入关键词，或条目全部未命中；条目为空，链路正常。 */
    data class Empty(
        val snapshot: FindState,
    ) : FindHostState

    /** 数据缺失：携带可读原因码，等待下一次条目回执恢复。 */
    data class Failed(
        val reasonCode: String,
        val snapshot: FindState,
    ) : FindHostState
}

/** 事件回执标记：OK 正常通过；INVALID 被规则拦截，状态不动。 */
enum class FindMark {

    OK,
    INVALID,
}

/**
 * 状态机回执：下一态 + 标记 + 可读原因码；被拒时状态保持原样。
 *
 * @param state 迁移后的搜索态
 * @param mark 判定标记；INVALID 时 [reasonCode] 非空
 * @param reasonCode 拦截原因码；正常通过为空串
 */
data class FindResult(
    val state: FindHostState,
    val mark: FindMark,
    val reasonCode: String,
)

/**
 * 设置项搜索打分状态机（纯 JVM，无网络、无渲染、不读系统时钟）。
 *
 * 迁移口径：
 - [FindEvent.Input] 只改关键词并清空旧命中，不自行生成结果；同词重复输入幂等。
 * - 条目按档位（标题前缀 3000 / 标题包含 2000 / 关键词包含 1500 / 首字母 1000）减词长修正打分，
 *   同分按词面字典序，再按标识字典序兜底。
 * - 未命中条目不进上屏清单；超出 [maxResults] 的命中条目逐条计截断丢弃。
 * - [FindEvent.Failure] 进入 Failed，携带原因码，后续正常回执可恢复。
 */
class SettingfindHost {

    private var keyword: String = ""
    private var matched: MutableList<MatchedEntry> = mutableListOf()
    private var dropped: Int = 0
    private var failed: Boolean = false
    private var failureCode: String = ""
    private var state: FindHostState = FindHostState.Empty(
        FindState("", emptyList(), 0),
    )
    private val recorder = SettingfindStatsRecorder()

    /** 投递一个搜索事件，返回迁移回执。 */
    fun accept(event: FindEvent): FindResult {
        recorder.recordEvent()
        return when (event) {
            is FindEvent.Input -> onInput(event.keyword)
            is FindEvent.Result -> onResult(event.entries, event.maxResults)
            is FindEvent.Failure -> onFailure(event.reasonCode)
            is FindEvent.Clear -> onClear()
            is FindEvent.Reset -> onReset()
        }
    }

    /** 当前状态只读副本。 */
    fun state(): FindHostState = state

    /** 当前宿主显式状态。 */
    fun stage(): FindStage = when (state) {
        is FindHostState.Ready -> FindStage.Ready
        is FindHostState.Degraded -> FindStage.Degraded
        is FindHostState.Empty -> FindStage.Empty
        is FindHostState.Failed -> FindStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SettingfindStats = recorder.snapshot()

    private fun onInput(raw: String): FindResult {
        val kw = raw.trim()
        if (kw == keyword) {
            // 同词重复 Input 幂等，状态不发生迁移。
            return FindResult(state, FindMark.OK, "")
        }
        keyword = kw
        matched.clear()
        dropped = 0
        failed = false
        failureCode = ""
        rebuild()
        return FindResult(state, FindMark.OK, "")
    }

    private fun onResult(entries: List<SettingEntry>, maxResults: Int): FindResult {
        if (maxResults <= 0) {
            recorder.recordRejected()
            return FindResult(state, FindMark.INVALID, "maxResultsNonPositive")
        }
        failed = false
        failureCode = ""
        val scored = mutableListOf<MatchedEntry>()
        for (e in entries) {
            val field = matchField(e, keyword)
            if (field == FindField.NONE) {
                continue
            }
            scored.add(
                MatchedEntry(
                    id = e.id,
                    title = e.title,
                    score = score(field, e.title),
                    field = field,
                    spans = spansFor(e.title, field, keyword),
                ),
            )
        }
        scored.sortWith(
            compareByDescending<MatchedEntry> { it.score }
                .thenBy { it.title }
                .thenBy { it.id },
        )
        val head = if (scored.size > maxResults) scored.subList(0, maxResults) else scored
        val tail = if (scored.size > maxResults) scored.subList(maxResults, scored.size) else emptyList()
        // 档位计数对全部命中条目归集；超出上限被截断的尾部条目同样落档，再逐条计丢弃。
        for (item in scored) {
            recordField(item.field)
        }
        for (item in tail) {
            recorder.recordDropped()
        }
        matched.clear()
        matched.addAll(head)
        dropped = tail.size
        rebuild()
        return FindResult(state, FindMark.OK, "")
    }

    private fun onFailure(reasonCode: String): FindResult {
        failed = true
        failureCode = reasonCode.trim()
        rebuild()
        return FindResult(state, FindMark.OK, "")
    }

    private fun onClear(): FindResult {
        keyword = ""
        matched.clear()
        dropped = 0
        failed = false
        failureCode = ""
        rebuild()
        return FindResult(state, FindMark.OK, "")
    }

    private fun onReset(): FindResult {
        keyword = ""
        matched.clear()
        dropped = 0
        failed = false
        failureCode = ""
        rebuild()
        return FindResult(state, FindMark.OK, "")
    }

    private fun matchField(e: SettingEntry, kw: String): FindField {
        if (kw.isEmpty()) {
            return FindField.NONE
        }
        if (e.title.startsWith(kw)) {
            return FindField.TITLE_PREFIX
        }
        if (e.title.contains(kw)) {
            return FindField.TITLE_CONTAIN
        }
        if (e.keywords.any { it.contains(kw) }) {
            return FindField.KEYWORD_CONTAIN
        }
        if (e.initials.startsWith(kw)) {
            return FindField.INITIAL
        }
        return FindField.NONE
    }

    private fun score(field: FindField, title: String): Int {
        val base = when (field) {
            FindField.TITLE_PREFIX -> 3000
            FindField.TITLE_CONTAIN -> 2000
            FindField.KEYWORD_CONTAIN -> 1500
            FindField.INITIAL -> 1000
            FindField.NONE -> 0
        }
        return base - minOf(title.length, 32)
    }

    private fun spansFor(title: String, field: FindField, kw: String): List<HighlightSpan> {
        return when (field) {
            FindField.TITLE_PREFIX, FindField.TITLE_CONTAIN -> spansInTitle(title, kw, field)
            FindField.KEYWORD_CONTAIN, FindField.INITIAL -> listOf(HighlightSpan(0, title.length, field))
            FindField.NONE -> emptyList()
        }
    }

    private fun spansInTitle(title: String, kw: String, field: FindField): List<HighlightSpan> {
        if (kw.isEmpty()) {
            return emptyList()
        }
        val out = mutableListOf<HighlightSpan>()
        var from = 0
        while (true) {
            val at = title.indexOf(kw, from)
            if (at < 0) {
                break
            }
            out.add(HighlightSpan(at, at + kw.length, field))
            from = at + kw.length
        }
        return out
    }

    private fun recordField(field: FindField) {
        when (field) {
            FindField.TITLE_PREFIX -> recorder.recordTitlePrefix()
            FindField.TITLE_CONTAIN -> recorder.recordTitleContain()
            FindField.KEYWORD_CONTAIN -> recorder.recordKeywordHit()
            FindField.INITIAL -> recorder.recordInitialHit()
            FindField.NONE -> Unit
        }
    }

    private fun rebuild() {
        val snapshot = FindState(keyword, matched.toList(), dropped)
        val next = when {
            failed -> FindHostState.Failed(failureCode, snapshot)
            keyword.isEmpty() -> FindHostState.Empty(snapshot)
            matched.isEmpty() -> FindHostState.Empty(snapshot)
            matched.all { it.field == FindField.TITLE_PREFIX } -> FindHostState.Ready(snapshot)
            else -> FindHostState.Degraded(
                snapshot,
                matched.filter { it.field != FindField.TITLE_PREFIX }.map { it.field },
            )
        }
        state = next
    }
}
