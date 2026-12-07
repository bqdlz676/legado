package io.legado.app.core.host.settinghint

import io.legado.app.core.host.settinghint.HintCandidate
import io.legado.app.core.host.settinghint.HintEvent
import io.legado.app.core.host.settinghint.HintMark
import io.legado.app.core.host.settinghint.HintSource
import io.legado.app.core.host.settinghint.HintStage
import io.legado.app.core.host.settinghint.HintState
import io.legado.app.core.host.settinghint.RankedHint
import io.legado.app.core.host.settinghint.SettinghintStats
import io.legado.app.core.host.settinghint.SettinghintStatsRecorder

/**
 * 提示态显式四态：Ready / Degraded / Empty / Failed。
 *
 * 为什么不用 null 或空列表代替状态：无关键词、有结果但含非前缀兜底、数据缺失
 * 是三种交互分流（占位提示 vs 正常上屏 + 弱兜底 vs 错误回填），视觉层必须按态区分。
 */
sealed interface HintHostState {

    /** 结果齐备，上屏条目全部前缀命中。 */
    data class Ready(
        val snapshot: HintState,
    ) : HintHostState

    /** 存在非前缀条目；[tailSources] 给出兜底条目的来源序列。 */
    data class Degraded(
        val snapshot: HintState,
        val tailSources: List<HintSource>,
    ) : HintHostState

    /** 尚未输入关键词，或候选全部未命中；条目为空，链路正常。 */
    data class Empty(
        val snapshot: HintState,
    ) : HintHostState

    /** 数据缺失：携带可读原因码，等待下一次候选回执恢复。 */
    data class Failed(
        val reasonCode: String,
        val snapshot: HintState,
    ) : HintHostState
}

/** 事件回执标记：OK 正常通过；INVALID 被规则拦截，状态不动。 */
enum class HintMark {

    OK,
    INVALID,
}

/**
 * 状态机回执：下一态 + 标记 + 可读原因码；被拒时状态保持原样。
 *
 * @param state 迁移后的提示态
 * @param mark 判定标记；INVALID 时 [reasonCode] 非空
 * @param reasonCode 拦截原因码；正常通过为空串
 */
data class HintResult(
    val state: HintHostState,
    val mark: HintMark,
    val reasonCode: String,
)

/**
 * 前缀候选与最近访问混排状态机（纯 JVM，无网络、无渲染、不读系统时钟）。
 *
 * 迁移口径：
 * - [HintEvent.Supply] 先取供给候选（前缀 / 包含），再并入命中关键词的最近访问项；
 *   同词面去重，供给候选来源优先于最近访问。
 * - 优先级：前缀 10000 > 最近访问 5000 + 新鲜度（0–1000）> 建议 3000；同分按词面字典序。
 * - 未命中候选不进上屏清单；超出 [maxResults] 的命中条目逐条计截断丢弃。
 * - [HintEvent.Failure] 进入 Failed，携带原因码，后续正常回执可恢复。
 */
class SettinghintHost {

    private var keyword: String = ""
    private var ranked: MutableList<RankedHint> = mutableListOf()
    private var dropped: Int = 0
    private val recentAccess: MutableMap<String, Long> = mutableMapOf()
    private var failed: Boolean = false
    private var failureCode: String = ""
    private var state: HintHostState = HintHostState.Empty(
        HintState("", emptyList(), 0),
    )
    private val recorder = SettinghintStatsRecorder()

    /** 投递一个提示事件，返回迁移回执。 */
    fun accept(event: HintEvent): HintResult {
        recorder.recordEvent()
        return when (event) {
            is HintEvent.Input -> onInput(event.keyword)
            is HintEvent.Supply -> onSupply(event.candidates, event.maxResults, event.nowMs)
            is HintEvent.Visit -> onVisit(event.text, event.nowMs)
            is HintEvent.Failure -> onFailure(event.reasonCode)
            is HintEvent.Clear -> onClear()
            is HintEvent.Reset -> onReset()
        }
    }

    /** 当前状态只读副本。 */
    fun state(): HintHostState = state

    /** 当前宿主显式状态。 */
    fun stage(): HintStage = when (state) {
        is HintHostState.Ready -> HintStage.Ready
        is HintHostState.Degraded -> HintStage.Degraded
        is HintHostState.Empty -> HintStage.Empty
        is HintHostState.Failed -> HintStage.Failed
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SettinghintStats = recorder.snapshot()

    private fun onInput(raw: String): HintResult {
        val kw = raw.trim()
        if (kw == keyword) {
            return HintResult(state, HintMark.OK, "")
        }
        keyword = kw
        ranked.clear()
        dropped = 0
        failed = false
        failureCode = ""
        rebuild()
        return HintResult(state, HintMark.OK, "")
    }

    private fun onSupply(candidates: List<HintCandidate>, maxResults: Int, nowMs: Long): HintResult {
        if (maxResults <= 0) {
            recorder.recordRejected()
            return HintResult(state, HintMark.INVALID, "maxResultsNonPositive")
        }
        if (nowMs < 0) {
            recorder.recordRejected()
            return HintResult(state, HintMark.INVALID, "negativeNow")
        }
        failed = false
        failureCode = ""
        val merged = mutableMapOf<String, RankedHint>()
        for (c in candidates) {
            val source = matchSource(c.text, keyword)
            if (source == HintSource.NONE) {
                continue
            }
            val recentAt = recentAccess[c.text] ?: 0L
            merged[c.text] = RankedHint(
                text = c.text,
                source = source,
                priority = priority(source, recentAt, nowMs),
                recentAt = recentAt,
            )
        }
        for ((text, at) in recentAccess) {
            if (!text.startsWith(keyword) && !text.contains(keyword)) {
                continue
            }
            if (merged.containsKey(text)) {
                continue
            }
            merged[text] = RankedHint(
                text = text,
                source = HintSource.RECENT,
                priority = priority(HintSource.RECENT, at, nowMs),
                recentAt = at,
            )
        }
        val scored = merged.values.toMutableList()
        scored.sortWith(
            compareByDescending<RankedHint> { it.priority }
                .thenBy { it.text },
        )
        val head = if (scored.size > maxResults) scored.subList(0, maxResults) else scored
        val tail = if (scored.size > maxResults) scored.subList(maxResults, scored.size) else emptyList()
        for (item in head) {
            recordSource(item.source)
        }
        for (item in tail) {
            recorder.recordDropped()
        }
        ranked.clear()
        ranked.addAll(head)
        dropped = tail.size
        rebuild()
        return HintResult(state, HintMark.OK, "")
    }

    private fun onVisit(text: String, nowMs: Long): HintResult {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            recorder.recordRejected()
            return HintResult(state, HintMark.INVALID, "blankText")
        }
        if (nowMs < 0) {
            recorder.recordRejected()
            return HintResult(state, HintMark.INVALID, "negativeNow")
        }
        recentAccess[trimmed] = nowMs
        recorder.recordVisit()
        return HintResult(state, HintMark.OK, "")
    }

    private fun onFailure(reasonCode: String): HintResult {
        failed = true
        failureCode = reasonCode.trim()
        rebuild()
        return HintResult(state, HintMark.OK, "")
    }

    private fun onClear(): HintResult {
        keyword = ""
        ranked.clear()
        dropped = 0
        recentAccess.clear()
        failed = false
        failureCode = ""
        rebuild()
        return HintResult(state, HintMark.OK, "")
    }

    private fun onReset(): HintResult {
        keyword = ""
        ranked.clear()
        dropped = 0
        recentAccess.clear()
        failed = false
        failureCode = ""
        rebuild()
        return HintResult(state, HintMark.OK, "")
    }

    private fun matchSource(text: String, kw: String): HintSource {
        if (kw.isEmpty()) {
            return HintSource.NONE
        }
        if (text.startsWith(kw)) {
            return HintSource.PREFIX
        }
        if (text.contains(kw)) {
            return HintSource.SUGGEST
        }
        return HintSource.NONE
    }

    private fun priority(source: HintSource, recentAt: Long, nowMs: Long): Int {
        val base = when (source) {
            HintSource.PREFIX -> 10000
            HintSource.RECENT -> 5000
            HintSource.SUGGEST -> 3000
            HintSource.NONE -> 0
        }
        val bonus = if (source == HintSource.RECENT && recentAt > 0) {
            val ageSec = (nowMs - recentAt) / 1000L
            if (ageSec >= 1000L) 0 else (1000L - ageSec).toInt()
        } else {
            0
        }
        return base + bonus
    }

    private fun recordSource(source: HintSource) {
        when (source) {
            HintSource.PREFIX -> recorder.recordPrefix()
            HintSource.RECENT -> recorder.recordRecent()
            HintSource.SUGGEST -> recorder.recordSuggest()
            HintSource.NONE -> Unit
        }
    }

    private fun rebuild() {
        val snapshot = HintState(keyword, ranked.toList(), dropped)
        val next = when {
            failed -> HintHostState.Failed(failureCode, snapshot)
            keyword.isEmpty() -> HintHostState.Empty(snapshot)
            ranked.isEmpty() -> HintHostState.Empty(snapshot)
            ranked.all { it.source == HintSource.PREFIX } -> HintHostState.Ready(snapshot)
            else -> HintHostState.Degraded(
                snapshot,
                ranked.filter { it.source != HintSource.PREFIX }.map { it.source },
            )
        }
        state = next
    }
}
