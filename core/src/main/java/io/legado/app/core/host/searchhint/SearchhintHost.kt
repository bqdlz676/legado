package io.legado.app.core.host.searchhint

import io.legado.app.core.host.searchhint.HintCandidate
import io.legado.app.core.host.searchhint.HintEvent
import io.legado.app.core.host.searchhint.HintStage
import io.legado.app.core.host.searchhint.HintState
import io.legado.app.core.host.searchhint.HintTier
import io.legado.app.core.host.searchhint.RankedCandidate
import io.legado.app.core.host.searchhint.SearchhintStats
import io.legado.app.core.host.searchhint.SearchhintStatsRecorder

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

    /** 存在非前缀条目；[tailTiers] 给出兜底条目的档位序列。 */
    data class Degraded(
        val snapshot: HintState,
        val tailTiers: List<HintTier>,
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

/** 宿主显式状态枚举，供视觉层按态分流；与 [HintHostState] 一一对应。 */
enum class HintStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 搜索提示打分状态机（纯 JVM，无网络、无渲染、不读系统时钟）。
 *
 * 迁移口径：
 * - [HintEvent.Input] 只改关键词并清空旧候选，不自行生成结果；同词重复输入幂等。
 * - 候选按档位（前缀 3000 / 包含 2000 / 首字母 1000）减词长修正打分，同分按词面字典序。
 * - 未命中候选不进上屏清单；超出 [maxResults] 的命中条目逐条计截断丢弃。
 * - [HintEvent.Failure] 进入 Failed，携带原因码，后续正常回执可恢复。
 */
class SearchhintHost {

    private var keyword: String = ""
    private var ranked: MutableList<RankedCandidate> = mutableListOf()
    private var dropped: Int = 0
    private var failed: Boolean = false
    private var failureCode: String = ""
    private var state: HintHostState = HintHostState.Empty(
        HintState("", emptyList(), 0),
    )
    private val recorder = SearchhintStatsRecorder()

    /** 投递一个提示事件，返回迁移回执。 */
    fun accept(event: HintEvent): HintResult {
        recorder.recordEvent()
        return when (event) {
            is HintEvent.Input -> onInput(event.keyword)
            is HintEvent.Result -> onResult(event.candidates, event.maxResults)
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
    fun stats(): SearchhintStats = recorder.snapshot()

    private fun onInput(raw: String): HintResult {
        val kw = raw.trim()
        if (kw == keyword) {
            // 同词重复 Input 幂等，状态不发生迁移。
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

    private fun onResult(candidates: List<HintCandidate>, maxResults: Int): HintResult {
        if (maxResults <= 0) {
            recorder.recordRejected()
            return HintResult(state, HintMark.INVALID, "maxResultsNonPositive")
        }
        failed = false
        failureCode = ""
        val scored = mutableListOf<RankedCandidate>()
        for (c in candidates) {
            val tier = matchTier(c, keyword)
            if (tier == HintTier.NONE) {
                continue
            }
            scored.add(
                RankedCandidate(
                    text = c.text,
                    initials = c.initials,
                    source = c.source,
                    tier = tier,
                    score = score(tier, c.text),
                ),
            )
        }
        scored.sortWith(
            compareByDescending<RankedCandidate> { it.score }
                .thenBy { it.text },
        )
        val head = if (scored.size > maxResults) scored.subList(0, maxResults) else scored
        val tail = if (scored.size > maxResults) scored.subList(maxResults, scored.size) else emptyList()
        for (item in head) {
            recordTier(item.tier)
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
        failed = false
        failureCode = ""
        rebuild()
        return HintResult(state, HintMark.OK, "")
    }

    private fun onReset(): HintResult {
        keyword = ""
        ranked.clear()
        dropped = 0
        failed = false
        failureCode = ""
        rebuild()
        return HintResult(state, HintMark.OK, "")
    }

    private fun matchTier(c: HintCandidate, kw: String): HintTier {
        if (kw.isEmpty()) {
            return HintTier.NONE
        }
        if (c.text.startsWith(kw)) {
            return HintTier.PREFIX
        }
        if (c.text.contains(kw)) {
            return HintTier.CONTAIN
        }
        if (c.initials.startsWith(kw)) {
            return HintTier.INITIAL
        }
        return HintTier.NONE
    }

    private fun score(tier: HintTier, text: String): Int {
        val base = when (tier) {
            HintTier.PREFIX -> 3000
            HintTier.CONTAIN -> 2000
            HintTier.INITIAL -> 1000
            HintTier.NONE -> 0
        }
        return base - minOf(text.length, 32)
    }

    private fun recordTier(tier: HintTier) {
        when (tier) {
            HintTier.PREFIX -> recorder.recordPrefix()
            HintTier.CONTAIN -> recorder.recordContain()
            HintTier.INITIAL -> recorder.recordInitial()
            HintTier.NONE -> Unit
        }
    }

    private fun rebuild() {
        val snapshot = HintState(keyword, ranked.toList(), dropped)
        val next = when {
            failed -> HintHostState.Failed(failureCode, snapshot)
            keyword.isEmpty() -> HintHostState.Empty(snapshot)
            ranked.isEmpty() -> HintHostState.Empty(snapshot)
            ranked.all { it.tier == HintTier.PREFIX } -> HintHostState.Ready(snapshot)
            else -> HintHostState.Degraded(
                snapshot,
                ranked.filter { it.tier != HintTier.PREFIX }.map { it.tier },
            )
        }
        state = next
    }
}
